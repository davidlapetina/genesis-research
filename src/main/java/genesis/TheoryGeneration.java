package genesis;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Generic typed productions and empirical screening, inspired by Colton et al., IJCAI 1999. */
final class TheoryGeneration {
    record Observation(List<Term> inputs,String outcome) {}
    record ConceptCandidate(Definition definition,List<Observation> observations,int observationWork) {}

    static Proposition conditional(Context context,int sort,long seed,boolean conjunction) {
        var locals=List.of(sort,sort);
        var terms=ConstructiveSearch.terms(context,locals,sort).stream().filter(t -> t instanceof Apply).toList();
        if (terms.isEmpty()) throw new IllegalStateException("No typed operation in the construction context");
        var rng=new Random(seed);
        var middle=terms.get(rng.nextInt(terms.size()));
        var first=new Atom(new Equality(new Variable(0),middle));
        var second=new Atom(new Equality(middle,new Variable(1)));
        var target=new Atom(new Equality(new Variable(0),new Variable(1)));
        Proposition rule=conjunction?new Implies(new Both(first,second),target):new Implies(first,new Implies(second,target));
        return close(locals,rule);
    }

    static Proposition existential(Context context,Statement observation,long seed) {
        var sorts=observation.sorts();
        var eq=observation.goal();
        int output=context.type(eq.left(),sorts);
        var fresh=new Variable(sorts.size());
        var left=seed%2==0?eq.left():eq.right();
        var right=seed%2==0?eq.right():eq.left();
        // Keep two related constraints on the same witness rather than selecting a full conjecture from a menu.
        var body=new Both(new Atom(new Equality(fresh,left)),new Atom(new Equality(fresh,right)));
        return close(sorts,new Some(output,body));
    }

    static ConceptCandidate concept(Scope scope,List<Integer> sorts,List<List<Term>> panel,long seed) {
        var terms=ConstructiveSearch.terms(scope.typed,sorts,sorts.getFirst());
        var pairs=new ArrayList<Definition>();
        var rhs=new Variable(sorts.size()-1);
        for (var term:terms) if (term instanceof Apply) {
            var atom=new Atom(new Equality(term,rhs));
            var prior=scope.definitions.entrySet().stream().filter(p->p.getValue().parameters().equals(sorts)).toList();
            if (!prior.isEmpty()) {
                var old=prior.get(Math.floorMod(seed,prior.size()));
                var args=java.util.stream.IntStream.range(0,sorts.size()).mapToObj(i->(Term)new Variable(i)).toList();
                pairs.add(new Definition(sorts,new Both(new Constructive.Relation(old.getKey(),args),atom)));
            }
            pairs.add(new Definition(sorts,atom));
        }
        java.util.Collections.shuffle(pairs,new Random(seed));
        var work=new ObservationalTerms.Budget(4000,()->false);
        var evaluator=new ObservationalEvaluator(scope.typed,24,80,512,work);
        var seenBehaviors=new LinkedHashSet<List<String>>();
        for (var old:scope.definitions.values()) if (old.parameters().equals(sorts)) {
            seenBehaviors.add(panel.stream().map(input->observe(old.body(),input,scope,evaluator)).toList());
        }
        for (var proposal:pairs) {
            var observations=panel.stream().map(input->new Observation(input,observe(proposal.body(),input,scope,evaluator))).toList();
            var behavior=observations.stream().map(Observation::outcome).toList();
            if (!behavior.contains("TRUE")||!behavior.contains("FALSE")||!seenBehaviors.add(behavior)) continue;
            scope.validate(proposal.body(),sorts,0);
            return new ConceptCandidate(proposal,observations,work.work());
        }
        return new ConceptCandidate(null,List.of(),work.work());
    }

    static Proposition conceptConsequence(int id,Definition definition,Scope scope) {
        var args=java.util.stream.IntStream.range(0,definition.parameters().size())
            .mapToObj(i->(Term)new Variable(i)).toList();
        var base=new Constructive.Relation(id,args);
        var body=scope.unfold(base);
        var exposed=body instanceof Both b?b.right():body;
        return close(definition.parameters(),new Implies(base,exposed));
    }

    static String observe(Proposition p,List<Term> inputs,Scope scope,ObservationalEvaluator evaluator) {
        return switch(p) {
            case Atom a -> {
                var left=evaluator.evaluate(a.equality().left(),inputs);
                var right=evaluator.evaluate(a.equality().right(),inputs);
                yield left==null||right==null?"UNKNOWN":left.equals(right)?"TRUE":"FALSE";
            }
            case Constructive.Relation r -> observe(scope.unfold(r),inputs,scope,evaluator);
            case Both b -> {
                String l=observe(b.left(),inputs,scope,evaluator),r=observe(b.right(),inputs,scope,evaluator);
                yield l.equals("FALSE")||r.equals("FALSE")?"FALSE":l.equals("TRUE")&&r.equals("TRUE")?"TRUE":"UNKNOWN";
            }
            case Implies i -> {
                String l=observe(i.premise(),inputs,scope,evaluator),r=observe(i.conclusion(),inputs,scope,evaluator);
                yield l.equals("FALSE")||r.equals("TRUE")?"TRUE":l.equals("TRUE")&&r.equals("FALSE")?"FALSE":"UNKNOWN";
            }
            case All ignored -> "UNKNOWN";
            case Some ignored -> "UNKNOWN";
        };
    }

    private TheoryGeneration() {}
}
