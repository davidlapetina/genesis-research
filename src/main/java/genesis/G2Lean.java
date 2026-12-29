package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static genesis.G2Universe.*;
import static genesis.LeanVerifier.Declaration;

/** Compiles table laws to explicit recursor and equality terms. Lean remains the admission authority. */
final class G2Lean {
    record Machine(String type,String prefix,Tables tables) {
        String node(int i) { return type+".k"+i; }
        String step() { return prefix+"Step"; }
        String view(int c) { return prefix+"View"+c; }
        String run() { return prefix+"Run"; }
    }
    record Link(String name,Machine from,Machine to,List<Integer> scope) {}
    record Batch(String status,int verified,int declarations,long bytes,long auditNanos,
                 String digest,String error,Map<String,LeanVerifier.Decision> roots) {}

    static List<Declaration> base(Machine raw) {
        var ds=new ArrayList<Declaration>();
        ds.add(enumeration("Act",ACTIONS));
        ds.add(enumeration("Mark",2));
        ds.add(new Declaration("Genesis.Word","inductive",
            "inductive Word : Type where\n  | nil : Word\n  | more : Act → Word → Word",null));
        machine(ds,raw,List.of(0,1));
        return ds;
    }

    static void machine(List<Declaration> out,Machine m,List<Integer> scope) {
        var type=m.type();
        out.add(enumeration(type,m.tables().size()));
        var rows=IntStream.range(0,ACTIONS).mapToObj(a->
            "(fun x => "+table(type,type,m.tables().size(),s->m.node(m.tables().step()[s][a]),"x")+")").toList();
        out.add(def(m.step(),"Act → "+type+" → "+type,
            "fun a => Act.rec (motive := fun _ => "+type+" → "+type+") "+String.join(" ",rows)+" a"));
        for(int ch:scope) out.add(def(m.view(ch),type+" → Mark",
            "fun x => "+table(type,"Mark",m.tables().size(),s->"Mark.k"+m.tables().view()[s][ch],"x")));
        out.add(def(m.run(),"Word → "+type+" → "+type,
            "fun w => Word.rec (motive := fun _ => "+type+" → "+type+
            ") (fun x => x) (fun a _ ih x => ih ("+m.step()+" a x)) w"));
    }

    static void link(List<Declaration> out,Link link,int[] map) { link(out,link,map,null); }

    static void link(List<Declaration> out,Link link,int[] map,boolean[][] factCoverage) {
        var f=link.from();var t=link.to();var name=link.name();
        out.add(def(name,f.type()+" → "+t.type(),
            "fun x => "+table(f.type(),t.type(),f.tables().size(),s->t.node(map[s]),"x")));
        String step=app(name,app(f.step(),"a","x"))+" = "+app(t.step(),"a",app(name,"x"));
        var cases=IntStream.range(0,ACTIONS).mapToObj(a->
            cellProof(f.type(),f.tables().size(),step.replace(" a ", " Act.k"+a+" "),i->"rfl")).toList();
        out.add(thm(name+"Step","∀ (a : Act) (x : "+f.type()+"), "+step,
            "fun a => Act.rec (motive := fun a => ∀ x : "+f.type()+", "+step+") "+String.join(" ",cases)+" a"));
        for(int c:link.scope()) {
            String view=app(f.view(c),"x")+" = "+app(t.view(c),app(name,"x"));
            out.add(thm(name+"View"+c,"∀ x : "+f.type()+", "+view,cellProof(f.type(),f.tables().size(),view,i->
                factCoverage!=null&&factCoverage[map[i]][c]?"(Eq.symm fact"+map[i]+"c"+c+")":"rfl")));
        }
        String commute=app(name,app(f.run(),"w","x"))+" = "+app(t.run(),"w",app(name,"x"));
        out.add(thm(name+"Run","∀ (w : Word) (x : "+f.type()+"), "+commute,
            "fun w => Word.rec (motive := fun w => ∀ x : "+f.type()+", "+commute+") (fun _ => rfl) "+
                "(fun a w ih x => "+trans(app("ih",app(f.step(),"a","x")),
                    app("congrArg",app(t.run(),"w"),app(name+"Step","a","x")))+") w"));
        for(int c:link.scope()) {
            String observation=app(f.view(c),app(f.run(),"w","x"))+" = "+app(t.view(c),app(t.run(),"w",app(name,"x")));
            out.add(thm(name+"Observe"+c,"∀ (w : Word) (x : "+f.type()+"), "+observation,
                "fun w x => "+trans(app(name+"View"+c,app(f.run(),"w","x")),
                    app("congrArg",t.view(c),app(name+"Run","w","x")))));
        }
    }

    static Declaration query(Machine raw,Query q,List<Link> links,String prefix,int targetClass) {
        String l=app(raw.run(),prefix,raw.node(q.left())),r=app(raw.run(),prefix,raw.node(q.right()));
        String left=app(raw.view(q.channel()),app(raw.run(),"w",l)),right=app(raw.view(q.channel()),app(raw.run(),"w",r));
        var last=links.getLast().to();
        String eq=app("Eq.refl",app(last.view(q.channel()),app(last.run(),"w",last.node(targetClass))));
        return thm("query"+q.id(),"∀ w : Word, "+left+" = "+right,
            "fun w => "+trans(lift(q.channel(),l,links),trans(eq,app("Eq.symm",lift(q.channel(),r,links)))));
    }

    static Declaration pairQuery(List<Declaration> context,Machine raw,Query q,Closure closure,String prefix,boolean[][] facts) {
        var pair=new Machine("Pair"+q.id(),"pair"+q.id(),closure.tables());
        var leftMap=new Link(pair.prefix()+"Left",pair,raw,List.of(q.channel()));
        var rightMap=new Link(pair.prefix()+"Right",pair,raw,List.of(q.channel()));
        machine(context,pair,List.of(q.channel()));
        link(context,leftMap,closure.pairs().stream().mapToInt(Pair::left).toArray(),facts);
        link(context,rightMap,closure.pairs().stream().mapToInt(Pair::right).toArray(),facts);
        String l=app(raw.run(),prefix,raw.node(q.left())),r=app(raw.run(),prefix,raw.node(q.right()));
        String left=app(raw.view(q.channel()),app(raw.run(),"w",l)),right=app(raw.view(q.channel()),app(raw.run(),"w",r));
        return thm("query"+q.id(),"∀ w : Word, "+left+" = "+right,
            "fun w => "+trans(app("Eq.symm",app(leftMap.name()+"Observe"+q.channel(),"w",pair.node(0))),
                app(rightMap.name()+"Observe"+q.channel(),"w",pair.node(0))));
    }

    static Declaration negative(Machine raw,Witness w) {
        String l=app(raw.view(w.probe().channel()),app(raw.run(),word(w.probe().word(),"Word.nil"),raw.node(w.left())));
        String r=app(raw.view(w.probe().channel()),app(raw.run(),word(w.probe().word(),"Word.nil"),raw.node(w.right())));
        String positive="(∀ P : Prop, P → P)",empty="(∀ P : Prop, P)";
        String family="(fun b => Mark.rec (motive := fun _ => Prop) "+
            (w.leftValue()==0?positive+" "+empty:empty+" "+positive)+" b)";
        return thm("counterexample","("+l+" = "+r+") → "+empty,
            "fun h => Eq.ndrec (motive := "+family+") (fun P p => p) h");
    }

    static Declaration observationFact(Machine raw,int i,int ch) {
        return thm("fact"+i+"c"+ch,app(raw.view(ch),raw.node(i))+" = Mark.k"+raw.tables().view()[i][ch],"rfl");
    }

    static String word(List<Integer> word,String tail) {
        for(int i=word.size()-1;i>=0;i--) tail=app("Word.more","Act.k"+word.get(i),tail);
        return tail;
    }

    static String prefix(List<Integer> word,List<Integer> macro) {
        if(!macro.isEmpty()&&word.size()>=macro.size()&&word.subList(0,macro.size()).equals(macro))
            return app("prefixMacro",word(word.subList(macro.size(),word.size()),"Word.nil"));
        return word(word,"Word.nil");
    }

    private static String lift(int ch,String object,List<Link> chain) {
        String result=null;
        for(var link:chain) {
            var step=app(link.name()+"Observe"+ch,"w",object);
            result=result==null?step:trans(result,step);
            object=app(link.name(),object);
        }
        return result;
    }

    static Batch audit(LeanVerifier verifier,Path folder,List<Declaration> context,List<Declaration> candidates) throws Exception {
        if(candidates.isEmpty()) return new Batch("EMPTY",0,context.size(),0,0,null,null,Map.of());
        long start=System.nanoTime();
        try {
            var checked=verifier.checkExercises(folder,context,candidates,6000);
            long nanos=System.nanoTime()-start;
            var result=new Batch("VERIFIED",candidates.size(),checked.batch().declarations(),
                Files.size(folder.resolve("Candidate.lean")),nanos,checked.batch().sourceSha256(),null,checked.roots());
            Storage015.commit(folder.resolve("receipt.json"),result);
            return result;
        } catch(IOException fault) {
            var source=folder.resolve("Candidate.lean");
            var exists=Files.isRegularFile(source);
            var result=new Batch("UNKNOWN_OR_REJECTED",0,context.size()+candidates.size(),exists?Files.size(source):0,
                System.nanoTime()-start,exists?Curriculum.sha(source):null,fault.getMessage(),Map.of());
            Files.createDirectories(folder);
            Storage015.commit(folder.resolve("receipt.json"),result);
            return result;
        }
    }

    static Declaration def(String name,String type,String value) {
        return new Declaration("Genesis."+name,"definition","noncomputable def "+name+" : "+type+" := "+value,null);
    }

    static Declaration thm(String name,String type,String proof) {
        return new Declaration("Genesis."+name,"theorem","theorem "+name+" : "+type+" := "+proof,null);
    }

    private static Declaration enumeration(String type,int length) {
        var cases=IntStream.range(0,length).mapToObj(i->"  | k"+i).toList();
        return new Declaration("Genesis."+type,"inductive","inductive "+type+" : Type where\n"+String.join("\n",cases),null);
    }

    private static String cellProof(String source,int size,String proposition,java.util.function.IntFunction<String> cases) {
        return "(fun x => "+source+".rec (motive := fun x => "+proposition+") "+
            String.join(" ",IntStream.range(0,size).mapToObj(cases).toList())+" x)";
    }

    private static String table(String type,String result,int size,java.util.function.IntFunction<String> values,String x) {
        return type+".rec (motive := fun _ => "+result+") "+
            String.join(" ",IntStream.range(0,size).mapToObj(values).toList())+" "+x;
    }

    private static String trans(String a,String b) { return app("Eq.trans",a,b); }
    private static String app(String name,String... args) { return "("+name+" "+String.join(" ",args)+")"; }

    private G2Lean() {}
}
