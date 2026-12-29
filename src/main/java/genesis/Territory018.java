package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.LeanVerifier.Declaration;

/** Conservative definitions and a typed, first-order experimental language. */
final class Territory018 {
    enum Sort { U, Seq, Tree, Bit }
    record Op(String name, Sort out, List<Sort> in, boolean constructor) {}
    record Term(String name, List<Term> args) {
        Term { args = List.copyOf(args); }
        String lean() {
            return args.isEmpty() ? name : "(" + name + " " + String.join(" ", args.stream().map(Term::lean).toList()) + ")";
        }
        int size() { return 1 + args.stream().mapToInt(Term::size).sum(); }
        boolean contains(String variable) {
            return name.equals(variable) || args.stream().anyMatch(t -> t.contains(variable));
        }
        Term map(java.util.function.UnaryOperator<Term> transform) {
            var changed = transform.apply(this);
            return changed.equals(this) ? new Term(name, args.stream().map(t -> t.map(transform)).toList()) : changed;
        }
    }
    record Eq(Term left, Term right) {
        String lean() { return left.lean() + " = " + right.lean(); }
        String key() {
            String a = left.lean(), b = right.lean();
            return a.compareTo(b) < 0 ? a + "=" + b : b + "=" + a;
        }
        int size() { return left.size() + right.size(); }
    }
    record Goal(List<Sort> binders, Sort witness, List<Eq> premises, Eq conclusion) {
        Goal { binders = List.copyOf(binders); premises = List.copyOf(premises); }
        String lean() {
            var inner = conclusion.lean();
            if (witness != null) inner = "W" + witness + " (fun w : " + witness + " => " + inner + ")";
            for (var p : premises.reversed()) inner = "(" + p.lean() + ") → " + inner;
            return (binders.isEmpty() ? "" : "∀ " + variables(binders) + ", ") + inner;
        }
        String key() { return binders + "/" + witness + "/" + premises.stream().map(Eq::key).toList() + "/" + conclusion.key(); }
    }
    record Rule(Term lhs, Term rhs) {}
    record Spec(String name, Sort focus, List<Op> ops, List<Declaration> basis, List<Rule> rules) {
        Op lookup(String name) {
            return ops.stream().filter(o -> o.name().equals(name)).findFirst().orElseThrow(() ->
                new IllegalArgumentException("Unknown symbol " + name));
        }
        List<Op> constructors(Sort sort) {
            return ops.stream().filter(o -> o.constructor() && o.out() == sort).toList();
        }
        Sort sort(Term term, Map<String,Sort> env) {
            if (env.containsKey(term.name()) && term.args().isEmpty()) return env.get(term.name());
            var op = lookup(term.name());
            if (op.in().size() != term.args().size()) throw new IllegalArgumentException("Wrong arity for " + op.name());
            for (int i = 0; i < op.in().size(); i++)
                if (sort(term.args().get(i),env) != op.in().get(i)) throw new IllegalArgumentException("Sort mismatch for " + op.name());
            return op.out();
        }
        void check(Goal goal) {
            var env = new HashMap<>(environment(goal.binders()));
            for (var p : goal.premises()) check(p,env);
            if (goal.witness() != null) env.put("w",goal.witness());
            check(goal.conclusion(),env);
        }
        void check(Eq eq, Map<String,Sort> env) {
            if (sort(eq.left(),env) != sort(eq.right(),env)) throw new IllegalArgumentException("Equality carrier mismatch");
        }
        Term value(Term term) {
            return value(term, new int[] {1500});
        }
        private Term value(Term term, int[] fuel) {
            if (--fuel[0] < 0) throw new IllegalArgumentException("Sample normalization limit");
            var current = new Term(term.name(),term.args().stream().map(t -> value(t,fuel)).toList());
            if (lookup(current.name()).constructor()) return current;
            for (var rule : rules) {
                var binds = new HashMap<String,Term>();
                if (match(rule.lhs(),current,binds)) return value(substitute(rule.rhs(),binds),fuel);
            }
            throw new IllegalArgumentException("No closed computation rule for " + current.name());
        }
    }

    static Term t(String op, Term... args) { return new Term(op,List.of(args)); }
    static String variables(List<Sort> sorts) {
        return String.join(" ", java.util.stream.IntStream.range(0,sorts.size())
            .mapToObj(i -> "(x" + i + " : " + sorts.get(i) + ")").toList());
    }
    static Map<String,Sort> environment(List<Sort> sorts) {
        var result = new java.util.LinkedHashMap<String,Sort>();
        for (int i = 0; i < sorts.size(); i++) result.put("x"+i,sorts.get(i));
        return result;
    }
    static Term substitute(Term term, Map<String,Term> binds) {
        return term.map(x -> x.args().isEmpty() ? binds.getOrDefault(x.name(),x) : x);
    }
    static boolean match(Term pattern, Term actual, Map<String,Term> bindings) {
        if (pattern.name().startsWith("$")) {
            var old = bindings.putIfAbsent(pattern.name(),actual);
            return old == null || old.equals(actual);
        }
        if (!pattern.name().equals(actual.name()) || pattern.args().size() != actual.args().size()) return false;
        for (int i = 0; i < pattern.args().size(); i++)
            if (!match(pattern.args().get(i),actual.args().get(i),bindings)) return false;
        return true;
    }

    static final List<String> NAMES = List.of("arithmetic","lists","trees","algebra","relations","logic");

    static Spec spec(String name) {
        var b = new Builder();
        b.op("U.z",Sort.U,true);
        b.op("U.s",Sort.U,true,Sort.U);
        return switch (name) {
            case "arithmetic" -> {
                arithmetic(b);
                yield b.spec(name,Sort.U);
            }
            case "lists" -> {
                arithmetic(b);
                lists(b);
                yield b.spec(name,Sort.Seq);
            }
            case "trees" -> {
                arithmetic(b);
                lists(b);
                trees(b);
                yield b.spec(name,Sort.Tree);
            }
            case "algebra", "relations" -> {
                finite(b,name.equals("relations"));
                yield b.spec(name,Sort.Bit);
            }
            case "logic" -> {
                arithmetic(b);
                b.declare("WU","inductive","inductive WU (p : U → Prop) : Prop where\n  | intro : (x : U) → p x → WU p");
                yield b.spec(name,Sort.U);
            }
            default -> throw new IllegalArgumentException("Unknown territory");
        };
    }

    private static void arithmetic(Builder b) {
        var a=t("$a"); var c=t("$c"); var z=t("U.z"); var s=t("U.s",a);
        b.fn("plus",Sort.U,List.of(Sort.U,Sort.U),
            "fun x y => U.rec y (fun _ r => U.s r) x",
            r(t("plus",z,c),c), r(t("plus",s,c),t("U.s",t("plus",a,c))));
        b.fn("times",Sort.U,List.of(Sort.U,Sort.U),
            "fun x y => U.rec U.z (fun _ r => plus y r) x",
            r(t("times",z,c),z),r(t("times",s,c),t("plus",c,t("times",a,c))));
    }
    private static void lists(Builder b) {
        b.declare("Seq","inductive","inductive Seq : Type where\n  | nil : Seq\n  | cons : U → Seq → Seq");
        b.op("Seq.nil",Sort.Seq,true); b.op("Seq.cons",Sort.Seq,true,Sort.U,Sort.Seq);
        var h=t("$h"); var a=t("$a"); var c=t("$c"); var nil=t("Seq.nil"); var cons=t("Seq.cons",h,a);
        b.fn("cat",Sort.Seq,List.of(Sort.Seq,Sort.Seq),
            "fun x y => Seq.rec y (fun h _ r => Seq.cons h r) x",
            r(t("cat",nil,c),c),r(t("cat",cons,c),t("Seq.cons",h,t("cat",a,c))));
        b.fn("rev",Sort.Seq,List.of(Sort.Seq),
            "fun x => Seq.rec Seq.nil (fun h _ r => cat r (Seq.cons h Seq.nil)) x",
            r(t("rev",nil),nil),r(t("rev",cons),t("cat",t("rev",a),t("Seq.cons",h,nil))));
        b.fn("mapS",Sort.Seq,List.of(Sort.Seq),
            "fun x => Seq.rec Seq.nil (fun h _ r => Seq.cons (U.s h) r) x",
            r(t("mapS",nil),nil),r(t("mapS",cons),t("Seq.cons",t("U.s",h),t("mapS",a))));
        b.fn("sumS",Sort.U,List.of(Sort.Seq),
            "fun x => Seq.rec U.z (fun h _ r => plus h r) x",
            r(t("sumS",nil),t("U.z")),r(t("sumS",cons),t("plus",h,t("sumS",a))));
    }
    private static void trees(Builder b) {
        b.declare("Tree","inductive","inductive Tree : Type where\n  | leaf : U → Tree\n  | fork : Tree → Tree → Tree");
        b.op("Tree.leaf",Sort.Tree,true,Sort.U); b.op("Tree.fork",Sort.Tree,true,Sort.Tree,Sort.Tree);
        var h=t("$h"); var a=t("$a"); var c=t("$c");
        var leaf=t("Tree.leaf",h); var fork=t("Tree.fork",a,c);
        b.fn("mirror",Sort.Tree,List.of(Sort.Tree),
            "fun x => Tree.rec Tree.leaf (fun _ _ l r => Tree.fork r l) x",
            r(t("mirror",leaf),leaf),r(t("mirror",fork),t("Tree.fork",t("mirror",c),t("mirror",a))));
        b.fn("flatten",Sort.Seq,List.of(Sort.Tree),
            "fun x => Tree.rec (fun h => Seq.cons h Seq.nil) (fun _ _ l r => cat l r) x",
            r(t("flatten",leaf),t("Seq.cons",h,t("Seq.nil"))),
            r(t("flatten",fork),t("cat",t("flatten",a),t("flatten",c))));
        b.fn("sumT",Sort.U,List.of(Sort.Tree),
            "fun x => Tree.rec (fun h => h) (fun _ _ l r => plus l r) x",
            r(t("sumT",leaf),h),r(t("sumT",fork),t("plus",t("sumT",a),t("sumT",c))));
    }
    private static void finite(Builder b, boolean relation) {
        b.declare("Bit","inductive","inductive Bit : Type where\n  | lo : Bit\n  | hi : Bit");
        b.op("Bit.lo",Sort.Bit,true); b.op("Bit.hi",Sort.Bit,true);
        var lo=t("Bit.lo"); var hi=t("Bit.hi"); var x=t("$x"); var y=t("$y");
        b.fn("flip",Sort.Bit,List.of(Sort.Bit),"fun x => Bit.rec Bit.hi Bit.lo x",
            r(t("flip",lo),hi),r(t("flip",hi),lo));
        b.fn("pick",Sort.Bit,List.of(Sort.Bit,Sort.Bit,Sort.Bit),"fun x y z => Bit.rec y z x",
            r(t("pick",lo,x,y),x),r(t("pick",hi,x,y),y));
        String op = relation ? "rel" : "op";
        b.fn(op,Sort.Bit,List.of(Sort.Bit,Sort.Bit),relation ?
            "fun x y => pick x Bit.hi y" : "fun x y => pick x y (flip y)",
            r(t(op,lo,y),relation ? hi : y),r(t(op,hi,y),relation ? y : t("flip",y)));
        if (relation) b.fn("chain",Sort.Bit,List.of(Sort.Bit,Sort.Bit,Sort.Bit),
            "fun x y z => pick (rel x y) Bit.lo (rel y z)",
            r(t("chain",x,y,t("$z")),t("pick",t("rel",x,y),lo,t("rel",y,t("$z")))));
    }
    private static Rule r(Term a,Term c) { return new Rule(a,c); }
    private static final class Builder {
        final List<Op> ops = new ArrayList<>();
        final List<Declaration> basis = new ArrayList<>();
        final List<Rule> rules = new ArrayList<>();
        void op(String n,Sort out,boolean ctor,Sort... in) { ops.add(new Op(n,out,List.of(in),ctor)); }
        void declare(String n,String kind,String source) { basis.add(new Declaration("Genesis."+n,kind,source,null)); }
        void fn(String n,Sort out,List<Sort> in,String body,Rule... equations) {
            op(n,out,false,in.toArray(Sort[]::new));
            declare(n,"definition","noncomputable def "+n+" : "+String.join(" → ",in.stream().map(Enum::name).toList())+" → "+out+" := "+body);
            for (var equation : equations) {
                var vars = new java.util.LinkedHashMap<String,Sort>();
                bind(equation.lhs(),out,vars);
                var names = new HashMap<String,Term>();
                var sorts = List.copyOf(vars.values());
                int i = 0;
                for (String v : vars.keySet()) names.put(v,t("x"+i++));
                String nm = "compute"+rules.size();
                var statement = new Eq(substitute(equation.lhs(),names),substitute(equation.rhs(),names));
                declare(nm,"theorem","theorem "+nm+" "+variables(sorts)+" : "+statement.lean()+" := rfl");
                rules.add(equation);
            }
        }
        void bind(Term term,Sort sort,Map<String,Sort> vars) {
            if (term.name().startsWith("$")) { vars.putIfAbsent(term.name(),sort); return; }
            var op = ops.stream().filter(o -> o.name().equals(term.name())).findFirst().orElseThrow();
            for(int i=0;i<term.args().size();i++) bind(term.args().get(i),op.in().get(i),vars);
        }
        Spec spec(String name,Sort focus) { return new Spec(name,focus,List.copyOf(ops),List.copyOf(basis),List.copyOf(rules)); }
    }

    private Territory018() {}
}
