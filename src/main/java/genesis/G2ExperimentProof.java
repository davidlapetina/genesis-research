package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static genesis.G2ExperimentTerms.*;
import static genesis.LeanVerifier.Declaration;

/** Independently checked proofs of extensional equality. Java observations have no admission authority. */
final class G2ExperimentProof {
    record Plan(String term,int splitNodes,String method,long constructionNanos) {}
    record Receipt(String name,LeanVerifier.Outcome audit,String source,long nativeNanos,long sourceBytes) {
        boolean verified() { return audit.decision().status()==LeanVerifier.Status.VERIFIED; }
    }

    static List<Declaration> basis() {
        return List.of(new Declaration("Genesis.TrialBit","inductive",
                "inductive TrialBit : Type where\n  | lo : TrialBit\n  | hi : TrialBit",null),
            G2Lean.def("trialNot","TrialBit → TrialBit","fun x => TrialBit.rec TrialBit.hi TrialBit.lo x"),
            G2Lean.def("trialAnd","TrialBit → TrialBit → TrialBit","fun x y => TrialBit.rec TrialBit.lo y x"),
            G2Lean.def("trialOr","TrialBit → TrialBit → TrialBit","fun x y => TrialBit.rec y TrialBit.hi x"));
    }

    static Plan plan(Expr a,Expr b,int width) {
        long start=System.nanoTime();
        var cap=new Counter(1536);
        var common=a.nodes().stream().filter(e->e.left()!=null&&b.nodes().contains(e))
            .sorted(Comparator.comparingInt(Expr::size).reversed().thenComparing(Expr::lean)).toList();
        var arguments=new ArrayList<Expr>();
        var l=a;var r=b;
        for(var sub:common) {
            if(!l.nodes().contains(sub)||!r.nodes().contains(sub)) continue;
            var alias=variable(width+arguments.size());
            l=l.replace(sub,alias);r=r.replace(sub,alias);
            arguments.add(sub);
        }
        try {
            var proof=provisional(l,r,cap);
            if(proof!=null) {
                for(int i=arguments.size()-1;i>=0;i--)
                    proof="((fun (x"+(width+i)+" : TrialBit) => "+proof+") "+arguments.get(i).lean()+")";
                return new Plan(lambda(width,proof),cap.n,arguments.isEmpty()?"bounded-structural":"shared-interface",System.nanoTime()-start);
            }
            if(!arguments.isEmpty()) {
                proof=provisional(a,b,cap);
                if(proof!=null) return new Plan(lambda(width,proof),cap.n,"bounded-structural",System.nanoTime()-start);
            }
        } catch(Limit stop) {
            return new Plan(null,cap.n,"censored",System.nanoTime()-start);
        }
        return new Plan(null,cap.n,"open",System.nanoTime()-start);
    }

    private static String provisional(Expr original,Expr alternative,Counter cap) {
        var a=definitional(original);
        var b=definitional(alternative);
        if(a.equals(b)) return "(Eq.refl "+a.lean()+")";
        cap.tick();
        if(a.op()==b.op()&&a.left()!=null) {
            var left=provisional(a.left(),b.left(),cap);
            if(left!=null) {
                if(a.right()==null) return "(congrArg trialNot "+left+")";
                var right=provisional(a.right(),b.right(),cap);
                if(right!=null) {
                    var op=symbol(a.op());
                    return "(Eq.trans (congrArg (fun h => ("+op+" h "+a.right().lean()+")) "+left+") "+
                        "(congrArg ("+op+" "+b.left().lean()+") "+right+"))";
                }
            }
        }
        int index=firstVariable(a,b);
        if(index<0) return null;
        var variable=variable(index);
        var lo=provisional(a.replace(variable,ZERO),b.replace(variable,ZERO),cap);
        if(lo==null) return null;
        var hi=provisional(a.replace(variable,ONE),b.replace(variable,ONE),cap);
        if(hi==null) return null;
        return "(TrialBit.rec (motive := fun x"+index+" => "+a.lean()+" = "+b.lean()+") "+lo+" "+hi+" x"+index+")";
    }

    private static int firstVariable(Expr a,Expr b) {
        return java.util.stream.Stream.concat(a.nodes().stream(),b.nodes().stream()).filter(e->e.op()==Op.VARIABLE)
            .mapToInt(Expr::index).findFirst().orElse(-1);
    }

    private static Expr definitional(Expr e) {
        if(e.left()==null) return e;
        var a=definitional(e.left());
        if(e.op()==Op.NOT) return a.equals(ZERO)?ONE:a.equals(ONE)?ZERO:gate(Op.NOT,a,null);
        var b=definitional(e.right());
        if(a.equals(ZERO)) return e.op()==Op.AND?ZERO:b;
        if(a.equals(ONE)) return e.op()==Op.AND?b:ONE;
        return gate(e.op(),a,b);
    }

    static String type(int width,Expr a,Expr b) {
        var out=new StringBuilder("∀ ");
        for(int i=0;i<width;i++) out.append("(x").append(i).append(" : TrialBit) ");
        return out.append(", ").append(a.lean()).append(" = ").append(b.lean()).toString();
    }

    static String lambda(int width,String body) {
        var out=new StringBuilder("fun ");
        for(int i=0;i<width;i++) out.append("x").append(i).append(" ");
        return out.append("=> ").append(body).toString();
    }

    static String applied(String name,int width) {
        var out=new StringBuilder("(").append(name);
        for(int i=0;i<width;i++) out.append(" x").append(i);
        return out.append(")").toString();
    }

    static Declaration theorem(String name,int width,Expr a,Expr b,String term) {
        return G2Lean.thm(name,type(width,a,b),term);
    }

    static Receipt verify(Path path,LeanVerifier verifier,List<Declaration> context,Declaration candidate) throws Exception {
        long start=System.nanoTime();
        var audit=verifier.verify(path,context.stream().map(Declaration::source).toList(),
            context.stream().map(Declaration::name).toList(),candidate.name(),candidate.kind(),candidate.source(),3000);
        var source=path.resolve("Candidate.lean");
        var result=new Receipt(candidate.name(),audit,source.toString(),System.nanoTime()-start,Files.size(source));
        Storage015.commit(path.resolve("receipt.json"),result);
        return result;
    }

    static Declaration refutation(Expr a,Expr b,int width,long assignment) {
        var l=a;var r=b;
        for(int i=0;i<width;i++) {
            var value=((assignment>>>i)&1)==0?ZERO:ONE;
            l=l.replace(variable(i),value);r=r.replace(variable(i),value);
        }
        boolean left=l.eval(0,new Counter(Integer.MAX_VALUE));
        if(left==r.eval(0,new Counter(Integer.MAX_VALUE))) throw new IllegalArgumentException("Invalid counterexample");
        String inhabited="(∀ P : Prop, P → P)",empty="(∀ P : Prop, P)";
        String family="(fun b => TrialBit.rec (motive := fun _ => Prop) "+
            (left?empty+" "+inhabited:inhabited+" "+empty)+" b)";
        return G2Lean.thm("rejectedHypothesis","("+l.lean()+" = "+r.lean()+") → "+empty,
            "fun h => Eq.ndrec (motive := "+family+") (fun P p => p) h");
    }

    private G2ExperimentProof() {}
}
