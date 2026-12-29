package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/**
 * Bounded conjecturing, independently audited theorem discovery and explicit countermodels.
 * The exploratory mode uses behavioral grouping as in Johansson and Smallbone (2021).
 */
public final class Theory018 {
    static final String EMPTY = "(∀ r : Prop, r)";
    static final int TIMEOUT = 4000;
    record Fact(String id, Goal goal, Declaration declaration, String source, String digest) {}
    record Attempt(String role, Goal goal, String status, String source, LeanVerifier.Outcome audit, List<String> used) {}
    record Resolution(String status, Goal goal, List<Attempt> attempts, List<String> acquired, List<String> used, long wallMillis) {}
    record Schedule(String territory, long seed, List<Goal> acquisition, List<Goal> challenges) {}
    record Row(String territory, long seed, String arm, String phase, int slot, Resolution result) {}

    static Goal parse(Spec spec, String input) {
        if (input.length() > 3500 || input.isBlank()) throw new IllegalArgumentException("Invalid proposition length");
        var p = new Parser(spec,input);
        var binders = new ArrayList<Sort>();
        if (p.take("∀") || p.take("forall")) {
            do {
                p.need("(");
                p.bind(binders, false);
                p.need(")");
            } while (p.peek().equals("("));
            p.need(",");
        }
        var premises = new ArrayList<Eq>();
        while (p.peek().equals("(") && p.parenthesizedPremise()) {
            p.need("(");
            premises.add(p.eq(0));
            p.need(")");
            if (!p.take("→") && !p.take("->")) throw new IllegalArgumentException("Expected implication");
            if (premises.size() > 4) throw new IllegalArgumentException("Too many premises");
        }
        Sort witness = null;
        if (p.take("∃") || p.take("exists")) {
            if (!spec.name().equals("logic")) throw new IllegalArgumentException("Existentials belong to constructive logic");
            p.bind(binders,true);
            witness = Sort.U;
            p.need(",");
        }
        var goal = new Goal(binders,witness,premises,p.eq(0));
        if (!p.peek().isEmpty()) throw new IllegalArgumentException("Unexpected token " + p.peek());
        spec.check(goal);
        return goal;
    }

    private static final class Parser {
        static final Pattern TOKENS = Pattern.compile("\\s+|->|[(),:=∀∃→]|[A-Za-z][A-Za-z0-9]*(?:\\.[A-Za-z][A-Za-z0-9]*)*");
        final Spec spec;
        final List<String> tokens = new ArrayList<>();
        final Map<String,String> aliases = new LinkedHashMap<>();
        int index;
        Parser(Spec spec,String text) {
            this.spec=spec;
            var matcher=TOKENS.matcher(text);
            int next=0;
            while(matcher.find()) {
                if(matcher.start()!=next) throw new IllegalArgumentException("Unsupported Lean syntax");
                next=matcher.end();
                if(!matcher.group().isBlank()) tokens.add(matcher.group());
            }
            if(next!=text.length() || tokens.size()>340) throw new IllegalArgumentException("Unsupported Lean syntax");
        }
        String peek() { return index<tokens.size()?tokens.get(index):""; }
        boolean take(String wanted) { if(!peek().equals(wanted)) return false; index++; return true; }
        void need(String wanted) { if(!take(wanted)) throw new IllegalArgumentException("Expected "+wanted); }
        String next() {
            if(peek().isEmpty()) throw new IllegalArgumentException("Incomplete proposition");
            return tokens.get(index++);
        }
        void bind(List<Sort> sorts,boolean witness) {
            String name=next();
            if (!name.matches("[a-z][A-Za-z0-9]*") || aliases.containsKey(name) || sorts.size()>=4)
                throw new IllegalArgumentException("Invalid or repeated binder");
            need(":");
            Sort sort=Sort.valueOf(next());
            if (witness && sort!=Sort.U) throw new IllegalArgumentException("Unsupported witness carrier");
            if(spec.constructors(sort).isEmpty()) throw new IllegalArgumentException("Carrier not declared in territory");
            aliases.put(name,witness?"w":"x"+sorts.size());
            if(!witness) sorts.add(sort);
        }
        boolean parenthesizedPremise() {
            int depth=0;
            for(int i=index;i<tokens.size();i++) {
                if(tokens.get(i).equals("(")) depth++;
                if(tokens.get(i).equals(")") && --depth==0)
                    return i+1<tokens.size() && List.of("→","->").contains(tokens.get(i+1));
            }
            return false;
        }
        Eq eq(int depth) {
            var a=term(depth); need("="); return new Eq(a,term(depth));
        }
        Term term(int depth) {
            if(depth>15) throw new IllegalArgumentException("Expression nesting exceeds limit");
            boolean parens=take("(");
            String name=next();
            var arguments=new ArrayList<Term>();
            String resolved=aliases.get(name);
            if(resolved==null) {
                var op=spec.lookup(name);
                for(int i=0;i<op.in().size();i++) arguments.add(term(depth+1));
                resolved=op.name();
            }
            if(parens) need(")");
            return new Term(resolved,arguments);
        }
    }

    static Resolution research(Spec spec, Goal goal, Path path, LeanVerifier verifier, List<Fact> memory,
                               String mode, boolean allowAdmission, long seed) throws Exception {
        spec.check(goal);
        Files.createDirectories(path);
        String identity = spec.name()+"/"+goal.key()+"/"+mode+"/"+allowAdmission+"/"+seed+"/"+memory.stream().map(Fact::digest).toList();
        Study017.commitOrCompare(path.resolve("request.json"),Map.of("identity",identity));
        var committed=path.resolve("result.json");
        if(Files.exists(committed)) {
            var saved=JsonFiles.JSON.readValue(committed.toFile(),Resolution.class);
            if(!saved.goal().equals(goal)) throw new IllegalStateException("Committed proposition changed");
            for(var a:saved.attempts()) authenticate(path,a);
            if(allowAdmission) for(var a:saved.attempts()) if(a.role().equals("helper") && a.status().equals("VERIFIED"))
                admit(path,a,memory);
            return saved;
        }
        long start=System.nanoTime();
        var attempts=new ArrayList<Attempt>();
        var fresh=new ArrayList<String>();
        var eligible = mode.equals("withheld") || mode.equals("direct") || mode.equals("matched") ? new ArrayList<Fact>() : new ArrayList<>(memory);
        var results = dual(spec,goal,path,verifier,eligible);
        attempts.addAll(results);
        var proof=results.get(0);
        var skeptic=results.get(1);
        if(proof.status().equals("VERIFIED") && skeptic.status().equals("VERIFIED"))
            throw new IllegalStateException("Conflicting independently audited outcomes");
        var added=new ArrayList<Fact>();
        if (!proof.status().equals("VERIFIED") && !skeptic.status().equals("VERIFIED") &&
            List.of("directed","withheld","matched","explore").contains(mode)) {
            List<Goal> candidates = mode.equals("explore") ? harvest(spec,seed,0,2).stream().toList() :
                generalize(spec,goal,seed);
            int slot=0;
            for(var candidate:candidates) {
                if(candidate.key().equals(goal.key()) || eligible.stream().anyMatch(f -> f.goal().key().equals(candidate.key()))) continue;
                if(slot==2) break;
                var review=attempt(spec,candidate,path,verifier,eligible,"helper",slot++,false);
                attempts.add(review);
                if(review.status().equals("VERIFIED")) {
                    var item=fact(path,review);
                    eligible.add(item);
                    added.add(item);
                    fresh.add(item.id());
                }
            }
            if(!added.isEmpty()) {
                proof=attempt(spec,goal,path,verifier,eligible,"retry",0,false);
                attempts.add(proof);
            }
        }
        var result=new Resolution(proof.status().equals("VERIFIED")?"PROVED":skeptic.status().equals("VERIFIED")?
            "REFUTED":"UNRESOLVED",goal,List.copyOf(attempts),List.copyOf(fresh),proof.used(),
            (System.nanoTime()-start)/1_000_000L);
        Storage015.commit(committed,result);
        if(allowAdmission) for(var item:added) keep(memory,item);
        return result;
    }

    private static List<Attempt> dual(Spec s,Goal g,Path p,LeanVerifier v,List<Fact> facts) throws Exception {
        try(var threads=Executors.newVirtualThreadPerTaskExecutor()) {
            var proof=threads.submit(() -> attempt(s,g,p,v,facts,"proof",0,false));
            var skeptic=threads.submit(() -> attempt(s,g,p,v,List.of(),"skeptic",0,true));
            try { return List.of(proof.get(),skeptic.get()); }
            catch(ExecutionException e) {
                if(e.getCause() instanceof Exception error) throw error;
                throw e;
            }
        }
    }

    private static void authenticate(Path path,Attempt a) throws Exception {
        if(a.audit()!=null) Factory012.check(path.resolve(a.source()).resolve("Candidate.lean"),a.audit().sourceSha256());
    }
    static void admit(Path path,Attempt a,List<Fact> memory) throws Exception {
        if (!a.role().equals("skeptic") && a.status().equals("VERIFIED")) keep(memory,fact(path,a));
    }
    private static void keep(List<Fact> memory,Fact item) {
        if(memory.stream().noneMatch(f -> f.goal().key().equals(item.goal().key()))) memory.add(item);
    }
    private static Fact fact(Path path,Attempt a) throws Exception {
        authenticate(path,a);
        var proofFile=path.resolve(a.source()).resolve("declaration.json");
        var decl=JsonFiles.JSON.readValue(proofFile.toFile(),Declaration.class);
        var source=path.resolve(a.source()).resolve("Candidate.lean");
        if(!a.audit().decision().equals(decl.recorded()) || !decl.name().equals("Genesis."+name(a.goal())) ||
            !Files.readString(source).contains(LeanEmitter.section(List.of(decl.source()))))
            throw new IllegalStateException("Uncommitted declaration receipt");
        return new Fact(decl.name(),a.goal(),decl,source.toString(),a.audit().sourceSha256());
    }
    private static String name(Goal g) { return "found"+Experiment.digest(g.key()).substring(0,20); }

    private static Attempt attempt(Spec spec,Goal goal,Path path,LeanVerifier verifier,List<Fact> available,
                                   String role,int slot,boolean refute) throws Exception {
        String id=name(goal)+(refute?"Refute":"");
        String nativeBody=refute?counterexample(spec,goal):Deduction018.prove(spec,goal,available);
        if(nativeBody==null) return new Attempt(role,goal,refute?"NO_COUNTERMODEL_IN_SAMPLE":"SEARCH_EXHAUSTED","",null,List.of());
        String statement=(refute?"("+goal.lean()+") → "+EMPTY:goal.lean());
        String declaration="theorem "+id+" : "+statement+" := "+nativeBody;
        var folder=Files.createTempDirectory(path,role+"-"+slot+"-");
        var context = new ArrayList<>(spec.basis());
        for(var f:available) {
            var source=Path.of(f.source());
            Factory012.check(source,f.digest());
            var declarationReceipt=f.declaration().recorded();
            if(declarationReceipt==null || declarationReceipt.status()!=LeanVerifier.Status.VERIFIED ||
                !declarationReceipt.axioms().isEmpty() || !declarationReceipt.forbidden().isEmpty() ||
                !f.id().equals("Genesis."+name(f.goal())) ||
                !Files.readString(source).contains(LeanEmitter.section(List.of(f.declaration().source()))))
                throw new IllegalStateException("Uncommitted library declaration");
            if(!f.goal().key().equals(goal.key())) context.add(f.declaration());
        }
        var result=verifier.verify(folder.resolve("native"),context.stream().map(Declaration::source).toList(),
            context.stream().map(Declaration::name).toList(),"Genesis."+id,"theorem",declaration,TIMEOUT);
        var audited=result.decision();
        if(audited.status()==LeanVerifier.Status.VERIFIED) {
            Storage015.commit(folder.resolve("native/declaration.json"),new Declaration("Genesis."+id,"theorem",declaration,audited));
        }
        Storage015.commit(folder.resolve("native/outcome.json"),result);
        Set<String> earlier = available.stream().map(Fact::id).collect(java.util.stream.Collectors.toSet());
        var used=audited.dependencies().stream().filter(earlier::contains).toList();
        return new Attempt(role,goal,audited.status().name(),path.relativize(folder.resolve("native")).toString(),result,used);
    }

    private static String counterexample(Spec spec,Goal goal) {
        if(goal.witness()!=null) return null;
        var sort=spec.sort(goal.conclusion().left(),environment(goal.binders()));
        for(var valuation:samples(spec,goal.binders(),180113,24)) {
            try {
                if(goal.premises().stream().anyMatch(eq -> !evaluate(spec,eq,valuation))) continue;
                var a=spec.value(substitute(goal.conclusion().left(),valuation));
                var b=spec.value(substitute(goal.conclusion().right(),valuation));
                if(a.equals(b)) continue;
                var passed=new ArrayList<>(valuation.values().stream().map(Term::lean).toList());
                goal.premises().forEach(eq->passed.add("(by rfl)"));
                var app="(claim "+String.join(" ",passed)+")";
                if(passed.isEmpty()) app="claim";
                return "fun claim => Eq.ndrec (motive := "+discriminator(spec,a,b,sort,0)+") (Eq.refl U.z) "+app;
            } catch(IllegalArgumentException limited) {
                // Out-of-budget finite evaluations carry no mathematical label.
            }
        }
        return null;
    }
    private static String discriminator(Spec spec,Term a,Term b,Sort sort,int depth) {
        String var="d"+depth;
        var branches=new ArrayList<String>();
        for(var ctor:spec.constructors(sort)) {
            var fields=java.util.stream.IntStream.range(0,ctor.in().size()).mapToObj(i->var+"a"+i).toList();
            String body=EMPTY;
            if(ctor.name().equals(a.name())) {
                body="(U.z = U.z)";
                if(a.name().equals(b.name())) {
                    int i=0;
                    while(a.args().get(i).equals(b.args().get(i))) i++;
                    body="("+discriminator(spec,a.args().get(i),b.args().get(i),ctor.in().get(i),depth+1)+" "+fields.get(i)+")";
                }
            }
            var binders=new ArrayList<>(fields);
            for(var child:ctor.in()) if(child==sort) binders.add(var+"ih"+binders.size());
            branches.add(binders.isEmpty()?body:"(fun "+String.join(" ",binders)+" => "+body+")");
        }
        return "(fun "+var+" : "+sort+" => "+sort+".rec (motive := fun _ => Prop) "+String.join(" ",branches)+" "+var+")";
    }

    private static boolean evaluate(Spec spec,Eq eq,Map<String,Term> env) {
        return spec.value(substitute(eq.left(),env)).equals(spec.value(substitute(eq.right(),env)));
    }
    private static List<Map<String,Term>> samples(Spec spec,List<Sort> vars,long seed,int count) {
        var random=new Random(seed);
        var result=new ArrayList<Map<String,Term>>();
        for(int sampling=0;sampling<count;sampling++) {
            var env=new LinkedHashMap<String,Term>();
            for(int i=0;i<vars.size();i++) {
                var sort=vars.get(i);
                var value=sort==Sort.Bit?t(((sampling>>i)&1)==0?"Bit.lo":"Bit.hi"):
                    sampleValue(spec,sort,random,sampling%4);
                env.put("x"+i,value);
            }
            result.add(env);
        }
        return result;
    }
    private static Term sampleValue(Spec spec,Sort sort,Random rng,int depth) {
        var options=spec.constructors(sort);
        var op=depth==0?options.getFirst():options.get(rng.nextInt(options.size()));
        return new Term(op.name(),op.in().stream().map(s->sampleValue(spec,s,rng,Math.max(0,depth-1))).toList());
    }

    static List<Term> terms(Spec spec,List<Sort> vars,Sort sort,int complexity,int limit) {
        var random=new Random(180113);
        var found=new LinkedHashSet<Term>();
        environment(vars).forEach((n,s)->{if(s==sort)found.add(t(n));});
        spec.constructors(sort).stream().filter(o->o.in().isEmpty()).forEach(o->found.add(t(o.name())));
        for(int i=0;i<Math.max(limit*5,160) && found.size()<limit;i++) {
            var term=generate(spec,vars,sort,1+i%complexity,random);
            if(term.size()<=25) found.add(term);
        }
        return found.stream().sorted(Comparator.comparingInt(Term::size)).toList();
    }

    private static Term generate(Spec s,List<Sort> vars,Sort sort,int depth,Random rng) {
        var opts=new ArrayList<Op>();
        environment(vars).forEach((name,ty)->{ if (ty==sort) opts.add(new Op(name,ty,List.of(),false)); });
        s.ops().stream().filter(o->o.out()==sort && (depth>0 || o.in().isEmpty())).forEach(opts::add);
        if(opts.isEmpty()) {
            var ctor=s.constructors(sort).getFirst();
            return new Term(ctor.name(),ctor.in().stream().map(c->generate(s,vars,c,0,rng)).toList());
        }
        var op=opts.get(rng.nextInt(opts.size()));
        return new Term(op.name(),op.in().stream().map(a->generate(s,vars,a,Math.max(0,depth-1),rng)).toList());
    }

    static List<Goal> harvest(Spec spec,long seed,int kind,int count) {
        var rng=new Random(seed);
        var result=new LinkedHashMap<String,Goal>();
        var carriers=new LinkedHashSet<>(List.of(spec.focus(),Sort.U));
        if(spec.name().equals("trees")) carriers.add(Sort.Seq);
        for(var focus:carriers) {
            for(int arity=1;arity<=3;arity++) {
                var vars=java.util.Collections.nCopies(arity,spec.focus());
                var sample=samples(spec,vars,seed,12);
                var seen=new LinkedHashMap<List<Term>,List<Term>>();
                for(int step=0;step<1900;step++) {
                    var term=generate(spec,vars,focus,1+step%(kind==0?3:5),rng);
                    if(term.size()>22) continue;
                    try {
                        var signature=sample.stream().map(e->spec.value(substitute(term,e))).toList();
                        var bucket=seen.computeIfAbsent(signature,k->new ArrayList<>());
                        if(bucket.contains(term)) continue;
                        for(var other:bucket) {
                            if(term.size()+other.size()<(kind==0?4:12) ||
                                environment(vars).keySet().stream().anyMatch(x->!term.contains(x) && !other.contains(x))) continue;
                            Eq eq=new Eq(term,other);
                            var goal=new Goal(vars,null,List.of(),eq);
                            result.putIfAbsent(goal.key(),goal);
                        }
                        if(bucket.size()<8) bucket.add(term);
                    } catch(IllegalArgumentException limited) {
                        // Reject samples with insufficient reduction fuel.
                    }
                }
            }
        }
        var ordered=new ArrayList<>(result.values());
        if(kind==0) ordered.sort(Comparator.comparingInt(g->g.conclusion().size()));
        else java.util.Collections.shuffle(ordered,rng);
        return ordered.stream().limit(count).toList();
    }

    static Goal raw(Spec spec,long seed) {
        var rng=new Random(seed);
        var sort=spec.focus();
        var vars=List.of(sort,sort);
        if(spec.name().equals("logic")) {
            var extended=List.of(Sort.U,Sort.U,Sort.U);
            Term left;
            do left=generate(spec,extended,Sort.U,3,rng); while(!left.contains("x2") || left.size()<3);
            return new Goal(vars,Sort.U,List.of(),new Eq(substitute(left,Map.of("x2",t("w"))),generate(spec,vars,sort,2,rng)));
        }
        Eq conclusion;
        do {
            conclusion=new Eq(generate(spec,vars,sort,3,rng),generate(spec,vars,sort,2,rng));
        } while(conclusion.left().equals(conclusion.right()) || conclusion.size()<5);
        var premises=sort==Sort.Bit ? List.of(new Eq(generate(spec,vars,sort,2,rng),t("Bit.hi"))) : List.<Eq>of();
        return new Goal(vars,null,premises,conclusion);
    }

    private static List<Goal> generalize(Spec spec,Goal goal,long seed) {
        var eq=goal.conclusion();
        if(goal.witness()!=null || !goal.premises().isEmpty() || goal.binders().size()>=4) return harvest(spec,seed,0,3);
        var both = new LinkedHashSet<Term>();
        subterms(eq.left(),both);
        var right = new LinkedHashSet<Term>();
        subterms(eq.right(),right);
        both.retainAll(right);
        var result=new ArrayList<Goal>();
        for(var repeated:both) {
            if(repeated.size()==1 || repeated.equals(eq.left()) || repeated.equals(eq.right())) continue;
            var all=new ArrayList<>(goal.binders());
            String newVar="x"+all.size();
            all.add(spec.sort(repeated,environment(goal.binders())));
            var lifted=new Eq(eq.left().map(x->x.equals(repeated)?t(newVar):x),eq.right().map(x->x.equals(repeated)?t(newVar):x));
            result.add(new Goal(all,null,List.of(),lifted));
        }
        // Projection of definition-connected candidate lemmas is useful even without a shared subterm.
        var symbols=new LinkedHashSet<Term>();
        subterms(eq.left(),symbols); subterms(eq.right(),symbols);
        var names=symbols.stream().map(Term::name).collect(java.util.stream.Collectors.toSet());
        harvest(spec,seed,0,24).stream().filter(g->!g.key().equals(goal.key()) &&
            (names.contains(g.conclusion().left().name()) || names.contains(g.conclusion().right().name())))
            .forEach(result::add);
        return result;
    }
    private static void subterms(Term term,Set<Term> out) {
        if(out.add(term)) term.args().forEach(a->subterms(a,out));
    }

    private Theory018() {}
}
