package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static genesis.G2ExperimentProof.*;
import static genesis.G2ExperimentTerms.*;
import static genesis.G2ForensicCertificates.*;

final class G2CompositionalForensics {
    private static final Path PROTOCOL=Path.of("GENESIS2_COMPOSITIONAL_FORENSIC_ADDENDUM.md");
    private static final String BIT="TrialBit",LO="TrialBit.lo",HI="TrialBit.hi",FALSE=LO+" = "+HI;
    record Signed(Expr expr,boolean high,String proof) {}
    record State(LinkedHashMap<Expr,Signed> known,ArrayList<Signed> branches) {}
    record Result(long seed,int width,int ordinal,String status,int nodes,int splits,int conflictLeaves,
                  long constructionNanos,long nativeNanos,long sourceBytes,long inclusiveNanos,Receipt receipt,Utility utility) {}

    public static void main(String[] args) throws Exception {
        Factory012.check(PROTOCOL,args[2]);
        var out=Files.createDirectory(Path.of(args[0]));
        var original=Path.of(args[1]);
        var cases=JsonFiles.JSON.readValue(original.toFile(),Case[].class);
        if(cases.length!=5) throw new IllegalStateException("Unexpected forensic docket");
        Storage015.commit(out.resolve("docket.json"),cases);
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Result>();
        for(var c:cases) {
            var dir=Files.createDirectory(out.resolve(c.seed()+"-"+c.ordinal()));
            long start=System.nanoTime();
            var tableau=new Tableau();
            String term=null,status="NO_COMPOSITIONAL_PROOF";
            try {
                term=tableau.prove(c);
            } catch(Limit cap) {
                status="CONSTRUCTION_CENSORED";
            }
            long construction=System.nanoTime()-start;
            Receipt nativeProof=null;
            Utility utility=null;
            if(term!=null) {
                nativeProof=verify(dir.resolve("native"),verifier,rules(),theorem("compositionalEquality",c.width(),
                    c.original(),c.hypothesis().expression(),term));
                status=nativeProof.audit().decision().status().name();
                if(nativeProof.verified()) utility=utility(c);
            }
            var row=new Result(c.seed(),c.width(),c.ordinal(),status,tableau.work.n,tableau.splits,tableau.conflicts,
                construction,nativeProof==null?0:nativeProof.nativeNanos(),nativeProof==null?0:nativeProof.sourceBytes(),
                System.nanoTime()-start,nativeProof,utility);
            Storage015.commit(dir.resolve("row.json"),row);
            rows.add(row);
            System.out.printf("%d/%d tableau %s in %d work, native %.3f s, workload %s%n",c.seed(),c.ordinal(),status,
                row.nodes(),row.nativeNanos()/1e9,utility);
        }
        Storage015.commit(out.resolve("result.json"),rows);
    }

    private static Utility utility(Case c) {
        var raw=new Counter(Integer.MAX_VALUE);
        var reduced=new Counter(Integer.MAX_VALUE);
        for(var task:c.workload()) {
            boolean a=task.apply(c.original()).demand(task.assignment(),raw,new java.util.HashMap<>());
            boolean b=task.apply(c.hypothesis().expression()).demand(task.assignment(),reduced,new java.util.HashMap<>());
            if(a!=b) throw new IllegalStateException("Certified programs disagree under execution");
        }
        return new Utility(raw.n,reduced.n,reduced.n*5<=raw.n*4);
    }

    private static final class Tableau {
        final Counter work=new Counter(10_000);
        int splits,conflicts,binder;

        String prove(Case c) {
            var low=refute(c.original(),false,c.hypothesis().expression());
            if(low==null) return null;
            var high=refute(c.original(),true,c.hypothesis().expression());
            if(high==null) return null;
            return lambda(c.width(),apply("tableauEquality",c.original().lean(),c.hypothesis().expression().lean(),
                "(fun ha hb => "+low+")","(fun ha hb => "+high+")"));
        }

        private String refute(Expr a,boolean sign,Expr b) {
            var s=new State(new LinkedHashMap<>(),new ArrayList<>());
            String conflict=assume(s,new Signed(a,sign,"ha"));
            if(conflict!=null) return conflict;
            conflict=assume(s,new Signed(b,!sign,"hb"));
            return conflict==null?search(s):conflict;
        }

        private String assume(State s,Signed fact) {
            work.tick();
            var e=fact.expr();
            var old=s.known().putIfAbsent(e,fact);
            if(old!=null) {
                if(old.high()==fact.high()) return null;
                conflicts++;
                var low=fact.high()?old:fact;
                var high=fact.high()?fact:old;
                return apply("Eq.trans",apply("Eq.symm",low.proof()),high.proof());
            }
            if(e.op()==Op.ZERO||e.op()==Op.ONE) {
                boolean actual=e.op()==Op.ONE;
                if(actual==fact.high()) return null;
                conflicts++;
                return actual?apply("Eq.symm",fact.proof()):fact.proof();
            }
            if(e.op()==Op.NOT)
                return assume(s,new Signed(e.left(),!fact.high(),apply("tableauNot"+bitName(fact.high()),e.left().lean(),fact.proof())));
            if(e.op()==Op.AND&&fact.high()||e.op()==Op.OR&&!fact.high()) {
                var name="tableau"+gateName(e.op())+bitName(fact.high());
                var left=new Signed(e.left(),fact.high(),apply(name+"L",e.left().lean(),e.right().lean(),fact.proof()));
                String conflict=assume(s,left);
                if(conflict!=null) return conflict;
                return assume(s,new Signed(e.right(),fact.high(),apply(name+"R",e.left().lean(),e.right().lean(),fact.proof())));
            }
            if(e.left()!=null) s.branches().add(fact);
            return null;
        }

        private String search(State s) {
            if(s.branches().isEmpty()) return null;
            work.tick();
            // Prefer a branch that has an immediately contradictory case, then use its shortest side.
            int index=0,score=Integer.MAX_VALUE;
            for(int i=0;i<s.branches().size();i++) {
                work.tick();
                var f=s.branches().get(i);
                int bias=conflictsWith(s,f.expr().left(),f.high())||conflictsWith(s,f.expr().right(),f.high())?0:10000;
                int value=bias+Math.min(f.expr().left().size(),f.expr().right().size());
                if(value<score) { index=i;score=value; }
            }
            var fact=s.branches().get(index);
            var e=fact.expr();
            int id=binder++;
            String a="left"+id,b="right"+id;
            splits++;
            String left=branch(s,index,new Signed(e.left(),fact.high(),a));
            if(left==null) return null;
            String right=branch(s,index,new Signed(e.right(),fact.high(),b));
            if(right==null) return null;
            return apply("tableau"+gateName(e.op())+bitName(fact.high())+"Cases",e.left().lean(),e.right().lean(),
                fact.proof(),"(fun "+a+" => "+left+")","(fun "+b+" => "+right+")");
        }

        private String branch(State orig,int used,Signed added) {
            var next=new State(new LinkedHashMap<>(orig.known()),new ArrayList<>(orig.branches()));
            next.branches().remove(used);
            String conflict=assume(next,added);
            return conflict==null?search(next):conflict;
        }

        private static boolean conflictsWith(State s,Expr e,boolean sign) {
            var previous=s.known().get(e);
            return previous!=null&&previous.high()!=sign;
        }
    }

    private static List<LeanVerifier.Declaration> rules() {
        var ds=new ArrayList<>(basis());
        ds.add(G2Lean.thm("tableauAbsurd","∀ {P : Prop}, ("+FALSE+") → P",
            "fun {P} h => (Eq.ndrec (motive := fun b => TrialBit.rec (motive := fun _ => Prop) (∀ Q : Prop, Q → Q) (∀ Q : Prop, Q) b) (fun Q q => q) h) P"));
        for(boolean sign:List.of(false,true)) {
            String proposition=apply("trialNot","a")+" = "+bit(sign)+" → a = "+bit(!sign);
            String yes="fun _ => rfl",no="fun h => Eq.symm h";
            ds.add(G2Lean.thm("tableauNot"+bitName(sign),"∀ a : "+BIT+", "+proposition,
                "fun a => TrialBit.rec (motive := fun a => "+proposition+") "+paren(sign?yes:no)+" "+paren(sign?no:yes)+" a"));
        }
        for(var op:List.of(Op.AND,Op.OR)) {
            boolean fixed=op==Op.AND;
            for(boolean left:List.of(true,false)) {
                String proposition=apply(symbol(op),"a","b")+" = "+bit(fixed)+" → "+(left?"a":"b")+" = "+bit(fixed);
                addBinary(ds,"tableau"+gateName(op)+bitName(fixed)+(left?"L":"R"),proposition,
                    (x,y)->output(op,x,y)==fixed?"fun _ => rfl":"fun h => tableauAbsurd "+impossible("h",fixed));
            }
            boolean split=!fixed;
            String prop=apply(symbol(op),"a","b")+" = "+bit(split)+" → (a = "+bit(split)+" → "+FALSE+") → (b = "+
                bit(split)+" → "+FALSE+") → "+FALSE;
            addBinary(ds,"tableau"+gateName(op)+bitName(split)+"Cases",prop,(x,y)->
                "fun h hl hr => "+(output(op,x,y)!=split?impossible("h",split):x==split?"hl rfl":"hr rfl"));
        }
        addBinary(ds,"tableauEquality","(a = "+LO+" → b = "+HI+" → "+FALSE+") → (a = "+HI+" → b = "+LO+" → "+
            FALSE+") → a = b",(x,y)->x==y?"fun _ _ => rfl":!x?"fun f _ => f rfl rfl":"fun _ f => Eq.symm (f rfl rfl)");
        return ds;
    }

    private static void addBinary(List<LeanVerifier.Declaration> ds,String name,String proposition,
                                  java.util.function.BiFunction<Boolean,Boolean,String> leaves) {
        var variants=new ArrayList<String>();
        for(boolean a:List.of(false,true)) {
            var motive=proposition.replaceAll("\\ba\\b",bit(a));
            variants.add("(fun b => TrialBit.rec (motive := fun b => "+motive+") "+
                paren(leaves.apply(a,false))+" "+paren(leaves.apply(a,true))+" b)");
        }
        ds.add(G2Lean.thm(name,"∀ (a b : "+BIT+"), "+proposition,
            "fun a => TrialBit.rec (motive := fun a => ∀ b : "+BIT+", "+proposition+") "+String.join(" ",variants)+" a"));
    }

    private static boolean output(Op op,boolean a,boolean b) { return op==Op.AND?a&&b:a||b; }
    private static String impossible(String h,boolean requested) { return requested?h:apply("Eq.symm",h); }
    private static String bit(boolean high) { return high?HI:LO; }
    private static String bitName(boolean high) { return high?"Hi":"Lo"; }
    private static String gateName(Op op) { return op==Op.AND?"And":"Or"; }
    private static String paren(String value) { return "("+value+")"; }
    private static String apply(String name,String... args) { return "("+name+" "+String.join(" ",args)+")"; }

    private G2CompositionalForensics() {}
}
