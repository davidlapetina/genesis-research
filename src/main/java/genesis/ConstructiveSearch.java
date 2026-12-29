package genesis;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Natural-deduction search over bounded typed goals, with the existing equational prover at leaves. */
final class ConstructiveSearch {
    record WitnessPattern(String head, int arity, List<Integer> argumentSlots) {
        WitnessPattern { argumentSlots=List.copyOf(argumentSlots); }
        static WitnessPattern of(Term term) {
            var args=Typed.children(term);
            String head=switch (term) {
                case Variable ignored -> "local";
                case Constructor ignored -> "constructor";
                case Apply ignored -> "operation";
            };
            var positions=term instanceof Variable v?List.of(v.index())
                :args.stream().map(a -> a instanceof Variable v?v.index():-1).toList();
            return new WitnessPattern(head,args.size(),positions);
        }
    }

    record Attempt(int sort,List<Integer> locals,Term term,WitnessPattern pattern,boolean branchClosed) {}
    record Result(Certificate certificate,int work,int branches,boolean exhausted,List<Attempt> witnesses) {}
    @FunctionalInterface
    interface WitnessSource {
        List<Term> propose(Scope scope,Some goal,List<Integer> locals,List<Proposition> facts,BooleanSupplier spend);
    }
    private record Fact(Proposition goal,Certificate proof,boolean split) {}
    private record Reached(Term term,Proof proof) {}

    private final Scope scope;
    private final int cap;
    private final BooleanSupplier expired;
    private final List<WitnessPattern> preferences;
    private final WitnessSource witnessSource;
    private final int equalityCap;
    private final List<Attempt> attempts=new ArrayList<>();
    private int steps, branches, nextLocal;

    ConstructiveSearch(Scope scope,int cap,BooleanSupplier expired,List<WitnessPattern> preferences) {
        this(scope,cap,expired,preferences,null,96);
    }

    ConstructiveSearch(Scope scope,int cap,BooleanSupplier expired,List<WitnessPattern> preferences,
                       WitnessSource witnessSource,int equalityCap) {
        this.scope=scope;
        this.cap=cap;
        this.expired=expired;
        this.preferences=List.copyOf(preferences);
        this.witnessSource=witnessSource;
        this.equalityCap=equalityCap;
    }

    Result prove(Proposition goal) {
        scope.validate(goal,List.of(),0);
        var proof=search(goal,List.of(),List.of(),0);
        return new Result(proof,steps,branches,stopped(),List.copyOf(attempts));
    }

    private boolean stopped() { return steps>=cap||expired.getAsBoolean(); }

    private boolean tick() {
        if (stopped()) return false;
        steps++;
        return true;
    }

    private Certificate search(Proposition goal,List<Integer> locals,List<Fact> facts,int depth) {
        if (depth>18||!tick()) return null;
        for (var fact:facts) if (fact.goal().equals(goal)) return fact.proof();
        var known=known(goal,locals,facts);
        if (known!=null) return known;
        return switch (goal) {
            case All a -> {
                yield wrap(Rule.FORALL,locals.size(),search(a.body(),extend(locals,a.sort()),facts,depth+1));
            }
            case Implies i -> {
                int slot=nextLocal++;
                var assumed=new Fact(i.premise(),Certificate.step(Rule.LOCAL,slot,0,0),false);
                yield wrap(Rule.ASSUMPTION,slot,search(i.conclusion(),locals,extend(facts,assumed),depth+1));
            }
            default -> finish(goal,locals,facts,depth);
        };
    }

    private Certificate known(Proposition goal,List<Integer> locals,List<Fact> facts) {
        for (var entry:scope.theorems.entrySet()) {
            var statement=entry.getValue().proposition();
            var arguments=new ArrayList<Term>();
            while (statement instanceof All a && arguments.size()<locals.size() && a.sort()==locals.get(arguments.size())) {
                statement=a.body();
                arguments.add(new Variable(arguments.size()));
            }
            if (arguments.size()<locals.size() && statement instanceof Some) continue;
            // Shift residual local binders under the current prefix, maintaining previously bound variables.
            var shift=new HashMap<Integer,Term>();
            for (int i=arguments.size();i<=5;i++) shift.put(i,new Variable(locals.size()+i-arguments.size()));
            statement=rename(statement,shift);
            if (statement.equals(goal)) {
                if (!tick()) return null;
                return new Certificate(Rule.VERIFIED,entry.getKey(),0,0,arguments,null,List.of());
            }
            if (statement instanceof Implies i && i.conclusion().equals(goal) && !i.premise().equals(goal)) {
                for (Fact fact:facts) if (fact.goal().equals(i.premise())&&tick()) {
                    var fn=new Certificate(Rule.VERIFIED,entry.getKey(),0,0,arguments,null,List.of());
                    return Certificate.step(Rule.APPLICATION,0,0,0,fn,fact.proof());
                }
            }
        }
        return null;
    }

    private Certificate finish(Proposition goal,List<Integer> locals,List<Fact> facts,int depth) {
        for (int i=0;i<facts.size();i++) {
            var fact=facts.get(i);
            if (fact.split()) continue;
            var expanded=new ArrayList<>(facts);
            expanded.set(i,new Fact(fact.goal(),fact.proof(),true));
            var proposition=fact.goal() instanceof Constructive.Relation r?scope.unfold(r):fact.goal();
            if (proposition instanceof Both pair) {
                int left=nextLocal++,right=nextLocal++;
                expanded.add(local(pair.left(),left));
                expanded.add(local(pair.right(),right));
                var result=search(goal,locals,expanded,depth+1);
                return result==null?null:Certificate.step(Rule.SPLIT,left,right,0,fact.proof(),result);
            }
            if (proposition instanceof Some some) {
                int h=nextLocal++;
                var underWitness=new ArrayList<>(expanded.stream()
                    .map(f -> new Fact(weaken(f.goal(),locals.size()),f.proof(),f.split())).toList());
                underWitness.add(local(some.body(),h));
                var result=search(weaken(goal,locals.size()),extend(locals,some.sort()),underWitness,depth+1);
                return result==null?null:Certificate.step(Rule.OPEN,locals.size(),h,0,fact.proof(),result);
            }
            if (proposition instanceof Atom && fact.goal() instanceof Constructive.Relation) {
                expanded.add(new Fact(proposition,fact.proof(),true));
                return search(goal,locals,expanded,depth+1);
            }
            if (proposition instanceof Implies implication) {
                for (Fact premise:facts) if (premise.goal().equals(implication.premise())) {
                    expanded.add(new Fact(implication.conclusion(),
                        Certificate.step(Rule.APPLICATION,0,0,0,fact.proof(),premise.proof()),false));
                    return search(goal,locals,expanded,depth+1);
                }
            }
        }
        return switch (goal) {
            case Atom a -> equality(a.equality(),locals,facts);
            case Constructive.Relation r -> search(scope.unfold(r),locals,facts,depth+1);
            case Both b -> {
                var left=search(b.left(),locals,facts,depth+1);
                var right=left==null?null:search(b.right(),locals,facts,depth+1);
                yield right==null?null:Certificate.step(Rule.CONJUNCTION,0,0,0,left,right);
            }
            case Some s -> witness(s,locals,facts,depth);
            default -> throw new IllegalStateException("Intro rule required");
        };
    }

    private static Fact local(Proposition goal,int slot) {
        return new Fact(goal,Certificate.step(Rule.LOCAL,slot,0,0),false);
    }

    private static Certificate wrap(Rule rule,int id,Certificate p) {
        return p==null?null:Certificate.step(rule,id,0,0,p);
    }

    private Certificate equality(Equality eq,List<Integer> locals,List<Fact> facts) {
        var usable=facts.stream().filter(f->f.goal() instanceof Atom).toList();
        var premises=usable.stream().map(f->((Atom)f.goal()).equality()).toList();
        Proof proof=premises.size()<2?null:connect(eq,premises);
        if (proof==null&&!stopped()) {
            var result=new TypedProofSearch(scope.typed,Math.min(cap-steps,equalityCap),expired,true)
                .prove(new Statement(locals,eq,premises,0));
            steps+=result.steps();
            proof=result.proof();
        }
        return proof==null?null:new Certificate(Rule.EQUALITY,0,0,0,List.of(),proof,
            usable.stream().map(Fact::proof).toList());
    }

    private Proof connect(Equality target,List<Equality> premises) {
        var frontier=new ArrayDeque<Reached>();
        var seen=new HashSet<Term>();
        frontier.add(new Reached(target.left(),null));
        seen.add(target.left());
        while (!frontier.isEmpty()) {
            var from=frontier.removeFirst();
            for (int i=0;i<premises.size();i++) {
                if (!tick()) return null;
                var edge=premises.get(i);
                boolean forward=edge.left().equals(from.term());
                if (!forward&&!edge.right().equals(from.term())) continue;
                var next=forward?edge.right():edge.left();
                if (!seen.add(next)) continue;
                Proof link=forward?new Hypothesis(i):new Symmetry(new Hypothesis(i));
                var path=from.proof()==null?link:new Chain(from.proof(),link);
                if (next.equals(target.right())) return path;
                frontier.addLast(new Reached(next,path));
            }
        }
        return null;
    }

    private Certificate witness(Some goal,List<Integer> locals,List<Fact> facts,int depth) {
        var proposed=witnessSource==null?terms(scope.typed,locals,goal.sort())
            :witnessSource.propose(scope,goal,locals,facts.stream().map(Fact::goal).toList(),this::tick);
        var candidates=new ArrayList<>(proposed);
        candidates.sort(Comparator.comparingInt(t -> preferences.contains(WitnessPattern.of(t))?0:1));
        for (var term:candidates.stream().limit(12).toList()) {
            if (!tick()) break;
            branches++;
            var result=search(instantiate(goal.body(),locals.size(),term),locals,facts,depth+1);
            attempts.add(new Attempt(goal.sort(),locals,term,WitnessPattern.of(term),result!=null));
            if (result!=null) return new Certificate(Rule.WITNESS,0,0,0,List.of(term),null,List.of(result));
        }
        return null;
    }

    static List<Term> baseTerms(Context context,List<Integer> locals,int sort) {
        var terms=new ArrayList<Term>();
        for (int i=0;i<locals.size();i++) if (locals.get(i)==sort) terms.add(new Variable(i));
        var constructors=context.data.get(sort);
        for (int i=0;i<constructors.size();i++) if (constructors.get(i).isEmpty()) terms.add(new Constructor(sort,i,List.of()));
        return List.copyOf(terms);
    }

    static List<Term> terms(Context context,List<Integer> locals,int sort) {
        var terms=new LinkedHashSet<>(baseTerms(context,locals,sort));
        context.operations.forEach((id,op)-> {
            if (op.output()!=sort) return;
            var choices=op.inputs().stream().map(t->baseTerms(context,locals,t)).toList();
            if (choices.stream().anyMatch(List::isEmpty)) return;
            terms.add(new Apply(id,choices.stream().map(List::getFirst).toList()));
        });
        var constructors=context.data.get(sort);
        for (int i=0;i<constructors.size();i++) {
            var choices=constructors.get(i).stream().map(t->baseTerms(context,locals,t)).toList();
            if (!choices.isEmpty()&&!choices.stream().anyMatch(List::isEmpty)) {
                terms.add(new Constructor(sort,i,choices.stream().map(List::getFirst).toList()));
            }
        }
        return List.copyOf(terms);
    }
}
