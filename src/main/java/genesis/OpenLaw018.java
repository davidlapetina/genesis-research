package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Independently checked implications between equations on a variable two-element operation. */
public final class OpenLaw018 {
    record Law(Eq premise,Eq conclusion,String origin) {}
    record Countermodel(int table,int left,int right) {}
    static final String BIT_LO="Bit.lo", BIT_HI="Bit.hi";
    static final String EMPTY=Theory018.EMPTY;
    static final List<String> FIELDS=List.of("k0","k1","k2","k3");

    public static void main(String[] args) throws Exception {
        var path=Files.createDirectories(Path.of(args[0])).toRealPath();
        var spec=spec("algebra");
        var basis=new ArrayList<>(spec.basis().subList(0,1));
        basis.add(new Declaration("Genesis.table","definition","""
            noncomputable def table (k0 k1 k2 k3 x y : Bit) : Bit :=
              Bit.rec (Bit.rec k0 k1 y) (Bit.rec k2 k3 y) x
            """,null));
        var cohort=generate();
        Study017.commitOrCompare(path.resolve("cohort.json"),cohort);
        var index=path.resolve("outcomes.json");
        if(Files.exists(index)) {
            for(var row:Study017.read(index))
                Factory012.check(path.resolve(row.required("certificate").asText()),
                    row.required("receipt").required("sourceSha256").asText());
            return;
        }
        var verifier=ObservationStudy.verifier();
        Native015.check(verifier,path.resolve("definitions"),basis,List.of(),4000);
        var results=new ArrayList<Map<String,Object>>();
        for(int i=0;i<cohort.size();i++) {
            var task=cohort.get(i);
            String name="law018case"+i;
            var model=countermodel(task);
            boolean valid=model==null;
            String candidate="theorem "+name+" : "+(valid?statement(task):"("+statement(task)+") → "+EMPTY)+
                " := "+(valid?theorem(task):refute(task,model));
            var folder=Files.createTempDirectory(path,"case-"+i+"-");
            var verdict=verifier.verify(folder.resolve("native"),basis.stream().map(Declaration::source).toList(),
                basis.stream().map(Declaration::name).toList(),"Genesis."+name,"theorem",candidate,4000);
            results.add(Map.of("law",task,"claim",valid?"PROOF":"REFUTATION","receipt",verdict,
                "certificate",path.relativize(folder.resolve("native/Candidate.lean")).toString(),
                "model",model==null?Map.of():model));
        }
        Storage015.commit(index,results);
    }

    private static List<Law> generate() {
        var rng=new Random(180881);
        var found=new ArrayList<Law>();
        var seen=new LinkedHashSet<String>();
        while(found.size()<12) {
            var a=new Eq(term(rng,3),term(rng,3));
            var b=new Eq(term(rng,3),term(rng,3));
            if(a.left().equals(a.right()) || b.left().equals(b.right()) || a.key().equals(b.key())) continue;
            if(a.size()<4 || b.size()<4) continue;
            boolean restricted=found.size()>=8;
            if(restricted && java.util.stream.IntStream.range(0,16).filter(t->failure(a,t)<0).count()<2) continue;
            if(seen.add(a.key()+"/"+b.key())) found.add(new Law(a,b,restricted?"internally supported premise":"raw term pair"));
        }
        return List.copyOf(found);
    }
    private static Term term(Random r,int depth) {
        if(depth==0 || r.nextInt(4)==0) return t(r.nextBoolean()?"x":"y");
        return t("f",term(r,depth-1),term(r,depth-1));
    }
    private static int failure(Eq eq,int table) {
        for(int i=0;i<4;i++) if(value(eq.left(),table,i/2,i%2)!=value(eq.right(),table,i/2,i%2)) return i;
        return -1;
    }
    private static int value(Term term,int table,int x,int y) {
        return switch(term.name()) {
            case "x"->x;
            case "y"->y;
            default->(table>>(2*value(term.args().get(0),table,x,y)+value(term.args().get(1),table,x,y)))&1;
        };
    }
    private static Countermodel countermodel(Law law) {
        for(int table=0;table<16;table++) {
            if(failure(law.premise(),table)>=0) continue;
            int bad=failure(law.conclusion(),table);
            if(bad>=0) return new Countermodel(table,bad/2,bad%2);
        }
        return null;
    }
    private static String point(Eq eq,List<String> fields,String x,String y) {
        return print(eq.left(),fields,x,y)+" = "+print(eq.right(),fields,x,y);
    }
    private static String print(Term term,List<String> fields,String x,String y) {
        return switch(term.name()) {
            case "x"->x;
            case "y"->y;
            default->"(table "+String.join(" ",fields)+" "+print(term.args().get(0),fields,x,y)+" "+
                print(term.args().get(1),fields,x,y)+")";
        };
    }
    private static String predicate(Eq eq,List<String> fields) {
        return "(∀ (x y : Bit), "+point(eq,fields,"x","y")+")";
    }
    private static String implication(Law law,List<String> fields) {
        return predicate(law.premise(),fields)+" → "+predicate(law.conclusion(),fields);
    }
    private static String statement(Law law) {
        return "∀ (k0 k1 k2 k3 : Bit), "+implication(law,FIELDS);
    }
    private static String bit(int i) { return i==0?BIT_LO:BIT_HI; }
    private static List<String> table(int n) { return java.util.stream.IntStream.range(0,4).mapToObj(i->bit((n>>i)&1)).toList(); }
    private static String rec(String binder,String motive,String lo,String hi) {
        return "(Bit.rec (motive := fun "+binder+" => "+motive+") ("+lo+") ("+hi+") "+binder+")";
    }
    private static String yes(Eq law,List<String> fields) {
        return "fun x y => "+rec("x",point(law,fields,"x","y"),
            rec("y",point(law,fields,BIT_LO,"y"),"rfl","rfl"),
            rec("y",point(law,fields,BIT_HI,"y"),"rfl","rfl"));
    }
    private static String contradiction(String eq,int a) {
        String low=a==0?"(U.z = U.z)":EMPTY;
        String high=a==0?EMPTY:"(U.z = U.z)";
        return "(Eq.ndrec (motive := fun b : Bit => Bit.rec (motive := fun _ => Prop) "+
            low+" "+high+" b) (Eq.refl U.z) ("+eq+"))";
    }
    private static String theorem(Law law) { return "fun k0 k1 k2 k3 => "+split(law,FIELDS,0,0); }
    private static String split(Law law,List<String> fields,int i,int assignment) {
        if(i==4) {
            int bad=failure(law.premise(),assignment);
            if(bad<0) return "fun _ => "+yes(law.conclusion(),fields);
            int start=value(law.premise().left(),assignment,bad/2,bad%2);
            return "fun h => "+contradiction("h "+bit(bad/2)+" "+bit(bad%2),start)+" "+predicate(law.conclusion(),fields);
        }
        var lo=new ArrayList<>(fields); lo.set(i,BIT_LO);
        var hi=new ArrayList<>(fields); hi.set(i,BIT_HI);
        return rec(FIELDS.get(i),implication(law,fields),split(law,lo,i+1,assignment),split(law,hi,i+1,assignment|(1<<i)));
    }
    private static String refute(Law law,Countermodel model) {
        var fields=table(model.table());
        int from=value(law.conclusion().left(),model.table(),model.left(),model.right());
        return "fun claim => "+contradiction("claim "+String.join(" ",fields)+" ("+yes(law.premise(),fields)+") "+
            bit(model.left())+" "+bit(model.right()),from);
    }
    private OpenLaw018() {}
}
