package genesis;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import static genesis.Typed.*;

/** Bounded constructive propositions. See Poesia et al. (2024), type-directed conjecturing.
 * Genesis uses a closed Java grammar and proof terms in the existing Lean audit boundary. */
final class Constructive {
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "logical")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Atom.class, name = "equality"),
        @JsonSubTypes.Type(value = Relation.class, name = "relation"),
        @JsonSubTypes.Type(value = Both.class, name = "conjunction"),
        @JsonSubTypes.Type(value = Implies.class, name = "implication"),
        @JsonSubTypes.Type(value = All.class, name = "universal"),
        @JsonSubTypes.Type(value = Some.class, name = "existential")
    })
    sealed interface Proposition permits Atom, Relation, Both, Implies, All, Some {}
    record Atom(Equality equality) implements Proposition {}
    record Relation(int id, List<Term> arguments) implements Proposition {
        Relation { arguments = List.copyOf(arguments); }
    }
    record Both(Proposition left, Proposition right) implements Proposition {}
    record Implies(Proposition premise, Proposition conclusion) implements Proposition {}
    record All(int sort, Proposition body) implements Proposition {}
    record Some(int sort, Proposition body) implements Proposition {}
    record Definition(List<Integer> parameters, Proposition body) implements Concept.Shape {
        Definition { parameters = List.copyOf(parameters); }
    }
    record Theorem(Proposition proposition, Certificate certificate) implements Concept.Shape {}

    enum Rule { EQUALITY, LOCAL, VERIFIED, FORALL, ASSUMPTION, CONJUNCTION, WITNESS, SPLIT, OPEN, APPLICATION,
        INSTANTIATE, CONVERT_EQUALITY, INDUCT_U }
    record Certificate(Rule rule, int first, int second, int third, List<Term> arguments, Proof equality,
                       List<Certificate> children) {
        Certificate { arguments = List.copyOf(arguments); children = List.copyOf(children); }
        static Certificate step(Rule rule, int first, int second, int third, Certificate... children) {
            return new Certificate(rule, first, second, third, List.of(), null, List.of(children));
        }
    }

    static final class Scope {
        final Context typed;
        final Map<Integer,Definition> definitions = new LinkedHashMap<>();
        final Map<Integer,Theorem> theorems = new LinkedHashMap<>();

        Scope(List<Concept.Proposal> prefix) {
            typed = new Context(prefix);
            for (var entry : prefix) {
                if (entry.shape() instanceof Definition d) definitions.put(entry.id(),d);
                if (entry.shape() instanceof Theorem t) theorems.put(entry.id(),t);
            }
        }

        void validate(Proposition p, List<Integer> locals, int depth) {
            if (depth > 10 || locals.size() > 5 || nodes(p) > 120 || !typed.data.keySet().containsAll(locals)) {
                throw new IllegalArgumentException("Constructive fragment bound or unknown sort");
            }
            switch (p) {
                case Atom a -> {
                    var eq = a.equality();
                    if (typed.type(eq.left(),locals) != typed.type(eq.right(),locals)) throw new IllegalArgumentException("Equality sorts differ");
                }
                case Relation r -> {
                    var def = definitions.get(r.id());
                    if (def == null || !r.arguments().stream().map(t -> typed.type(t,locals)).toList().equals(def.parameters())) {
                        throw new IllegalArgumentException("Unknown relation or argument sort");
                    }
                }
                case Both b -> { validate(b.left(),locals,depth+1); validate(b.right(),locals,depth+1); }
                case Implies i -> { validate(i.premise(),locals,depth+1); validate(i.conclusion(),locals,depth+1); }
                case All a -> validate(a.body(),extend(locals,a.sort()),depth+1);
                case Some s -> validate(s.body(),extend(locals,s.sort()),depth+1);
            }
        }

        Proposition unfold(Relation r) {
            var def = definitions.get(r.id());
            var args = new HashMap<Integer,Term>();
            for (int i=0;i<r.arguments().size();i++) args.put(i,r.arguments().get(i));
            return rename(def.body(), args);
        }
    }

    static <T> List<T> extend(List<T> list, T item) {
        var result = new ArrayList<>(list);
        result.add(item);
        return List.copyOf(result);
    }

    static Proposition rename(Proposition p, Map<Integer,Term> replacements) {
        return switch (p) {
            case Atom a -> new Atom(substitute(a.equality(),replacements));
            case Relation r -> new Relation(r.id(),r.arguments().stream().map(x -> substitute(x,replacements)).toList());
            case Both b -> new Both(rename(b.left(),replacements),rename(b.right(),replacements));
            case Implies i -> new Implies(rename(i.premise(),replacements),rename(i.conclusion(),replacements));
            case All a -> new All(a.sort(),rename(a.body(),replacements));
            case Some s -> new Some(s.sort(),rename(s.body(),replacements));
        };
    }

    /** Substitute into the current binder and lower only indices for binders inside it. */
    static Proposition instantiate(Proposition body, int binder, Term value) {
        var map = new HashMap<Integer,Term>();
        map.put(binder,value);
        for (int i=binder+1;i<=5;i++) map.put(i,new Variable(i-1));
        return rename(body,map);
    }

    static Proposition weaken(Proposition proposition,int slot) {
        var shift=new HashMap<Integer,Term>();
        for (int i=slot;i<=5;i++) shift.put(i,new Variable(i+1));
        return rename(proposition,shift);
    }

    static Proposition close(List<Integer> sorts, Proposition proposition) {
        for (int i=sorts.size()-1;i>=0;i--) proposition = new All(sorts.get(i),proposition);
        return proposition;
    }

    static int nodes(Proposition p) {
        return 1 + switch (p) {
            case Atom a -> Typed.nodes(a.equality());
            case Relation r -> r.arguments().stream().mapToInt(Typed::nodes).sum();
            case Both b -> nodes(b.left())+nodes(b.right());
            case Implies i -> nodes(i.premise())+nodes(i.conclusion());
            case All a -> nodes(a.body());
            case Some s -> nodes(s.body());
        };
    }

    private static String sort(int id, IntFunction<String> names) { return id==U?"U":names.apply(id); }

    static String key(Definition d, IntFunction<String> names) {
        return "predicate:" + d.parameters().stream().map(n -> sort(n,names)).toList() + key(d.body(),names);
    }

    static String key(Proposition p, IntFunction<String> names) {
        return switch(p) {
            case Atom a -> {
                var eq=a.equality();
                var x=Typed.key(eq.left(),names); var y=Typed.key(eq.right(),names);
                yield x.compareTo(y)<=0?x+"="+y:y+"="+x;
            }
            case Relation r -> names.apply(r.id())+r.arguments().stream().map(t -> Typed.key(t,names)).toList();
            case Both b -> {
                var x=key(b.left(),names); var y=key(b.right(),names);
                yield x.compareTo(y)<=0?"and("+x+","+y+")":"and("+y+","+x+")";
            }
            case Implies i -> "if("+key(i.premise(),names)+","+key(i.conclusion(),names)+")";
            case All a -> "forall("+sort(a.sort(),names)+","+key(a.body(),names)+")";
            case Some s -> "exists("+sort(s.sort(),names)+","+key(s.body(),names)+")";
        };
    }

    static List<String> references(Concept.Shape shape) {
        var result = new TreeSet<String>();
        IntFunction<String> names = id -> { result.add("Genesis.c"+id); return "c"+id; };
        switch (shape) {
            case Definition d -> key(d,names);
            case Theorem t -> { key(t.proposition(),names); proofReferences(t.certificate(),result,names); }
            default -> throw new IllegalArgumentException("Expected constructive declaration");
        }
        return List.copyOf(result);
    }

    private static void proofReferences(Certificate p, TreeSet<String> result, IntFunction<String> names) {
        if (p.rule()==Rule.VERIFIED) names.apply(p.first());
        p.arguments().forEach(t -> Typed.key(t,names));
        if (p.equality()!=null) result.addAll(Typed.proofReferences(p.equality()));
        p.children().forEach(child -> proofReferences(child,result,names));
    }

    static String lean(Concept.Proposal proposal) {
        return switch (proposal.shape()) {
            case Definition d -> {
                var signature = new StringBuilder();
                for (int i=0;i<d.parameters().size();i++) signature.append(bind(i,d.parameters().get(i)));
                yield "def "+proposal.name()+signature+" : Prop :=\n  "+lean(d.body(),d.parameters().size(),0)+"\n";
            }
            case Theorem t -> "theorem "+proposal.name()+" : "+lean(t.proposition(),0,0)+" :=\n  "+emit(t.certificate())+"\n";
            default -> throw new IllegalArgumentException("Expected constructive declaration");
        };
    }

    private static String bind(int index,int sort) { return " (v"+index+" : "+TypedLean.sort(sort)+")"; }

    static String lean(Proposition p,int variables,int level) {
        String result="r"+level;
        return switch (p) {
            case Atom a -> "("+TypedLean.eq(a.equality())+")";
            case Relation r -> application("c"+r.id(),r.arguments().stream().map(TypedLean::term).toList());
            case Implies i -> "("+lean(i.premise(),variables,level+1)+" → "+lean(i.conclusion(),variables,level+1)+")";
            case Both b -> "(∀ ("+result+" : Prop), ("+lean(b.left(),variables,level+1)+" → "+
                lean(b.right(),variables,level+1)+" → "+result+") → "+result+")";
            case All a -> "(∀"+bind(variables,a.sort())+", "+lean(a.body(),variables+1,level+1)+")";
            case Some s -> "(∀ ("+result+" : Prop), (∀"+bind(variables,s.sort())+", "+
                lean(s.body(),variables+1,level+1)+" → "+result+") → "+result+")";
        };
    }

    private static String application(String head,List<String> args) {
        return args.isEmpty()?head:"("+head+" "+String.join(" ",args)+")";
    }

    private static String h(int index) { return "h"+index; }

    private static String emit(Certificate p) {
        var c=p.children();
        return switch (p.rule()) {
            case EQUALITY -> {
                String proof=TypedLean.proof(p.equality());
                var required=java.util.regex.Pattern.compile("\\bhyp([0-9]+)\\b").matcher(proof);
                var used=new TreeSet<Integer>();
                while (required.find()) used.add(Integer.parseInt(required.group(1)));
                for (int i:used.descendingSet()) if (i<c.size()) {
                    proof="(let hyp"+i+" := "+emit(c.get(i))+"; "+proof+")";
                }
                yield proof;
            }
            case LOCAL -> h(p.first());
            case VERIFIED -> application("c"+p.first(),p.arguments().stream().map(TypedLean::term).toList());
            case FORALL -> "(fun v"+p.first()+" => "+emit(c.getFirst())+")";
            case ASSUMPTION -> "(fun "+h(p.first())+" => "+emit(c.getFirst())+")";
            case CONJUNCTION -> "(fun _ k => k "+emit(c.get(0))+" "+emit(c.get(1))+")";
            case WITNESS -> "(fun _ k => k "+TypedLean.term(p.arguments().getFirst())+" "+emit(c.getFirst())+")";
            case SPLIT -> "("+emit(c.get(0))+" _ (fun "+h(p.first())+" "+h(p.second())+" => "+emit(c.get(1))+"))";
            case OPEN -> "("+emit(c.get(0))+" _ (fun v"+p.first()+" "+h(p.second())+" => "+emit(c.get(1))+"))";
            case APPLICATION -> "("+emit(c.get(0))+" "+emit(c.get(1))+")";
            case INSTANTIATE -> application(emit(c.getFirst()),List.of(TypedLean.term(p.arguments().getFirst())));
            case CONVERT_EQUALITY -> "(show "+TypedLean.eq(new Equality(p.arguments().get(0),p.arguments().get(1)))
                +" from "+emit(c.getFirst())+")";
            case INDUCT_U -> "(U.rec (motive := fun v"+p.first()+" => "+
                TypedLean.eq(new Equality(p.arguments().get(0),p.arguments().get(1)))+") "+emit(c.get(0))+
                " (fun v"+p.first()+" "+h(p.second())+" => "+emit(c.get(1))+") v"+p.first()+")";
        };
    }

    private Constructive() {}
}
