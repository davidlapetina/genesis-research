package genesis;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

import static genesis.Induction019.Fact;

/** Isolated external research projects with an explicit knowledge gate and frozen weights. */
final class Research020 {
    record Result(String id,boolean knowledgeEnabled,boolean weightUpdates,Repair019.Episode proof) {}
    record ActionResult(RepairCodec020.Action action,Repair019.Proof initial,Repair019.Proof proposed,Repair019.Proof finalProof) {}

    static Result submit(Path run,String territory,String input,boolean persistent) throws Exception {
        var spec=World020.spec(territory,4);
        var goal=Theory018.parse(spec,input);
        var home=Files.createDirectories(run.resolve("external"));
        var memory=home.resolve(territory+"-memory.json");
        try(var channel=FileChannel.open(home.resolve(territory+".lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
            var lock=channel.tryLock()) {
            if(lock==null) throw new IllegalStateException("Territory is busy");
            var facts=persistent&&Files.exists(memory)?
                new ArrayList<>(List.of(JsonFiles.JSON.readValue(memory.toFile(),Fact[].class))):new ArrayList<Fact>();
            var identity=territory+"/"+persistent+"/"+goal.lean()+"/"+facts.stream().map(Fact::digest).toList();
            var id=Experiment.digest(identity).substring(0,24);
            var folder=Files.createDirectories(home.resolve(id));
            Study017.commitOrCompare(folder.resolve("project.json"),Map.of("territory",territory,"goal",goal,
                "knowledgeEnabled",persistent,"weightUpdates",false,"provenance","external","library",facts));
            var proof=Repair019.episode(folder,spec,goal,ObservationStudy.verifier(),facts,List.of(),persistent?"persistent":"critic-withheld");
            if(persistent) {
                for(var repair:proof.interventions()) if(repair.proof()!=null) add(facts,repair.proof().fact());
                var completed=proof.last()==null?proof.first():proof.last();
                add(facts,completed.fact());
                Storage015.commit(memory,facts);
            }
            return new Result(id,persistent,false,proof);
        }
    }

    private static void add(List<Fact> facts,Fact candidate) {
        if(candidate!=null&&facts.stream().noneMatch(f->f.id().equals(candidate.id()))) facts.add(candidate);
    }

    static ActionResult adjudicate(Path run,String territory,String statement,List<Integer> program) throws Exception {
        var qualification=Study017.read(run.resolve("qualification.json"));
        if(!qualification.required("qualified").asBoolean()) throw new IllegalStateException("The v0.20 acquisition gate is closed");
        var spec=World020.spec(territory,4);
        var target=Theory018.parse(spec,statement);
        var action=RepairCodec020.decode(spec,program);
        if(action.lemma()!=null&&Lineage019.canonical(action.lemma()).equals(Lineage019.canonical(target)))
            throw new IllegalArgumentException("The original target cannot serve as its own repair");
        var docket=Files.createDirectories(run.resolve("model-actions"));
        var path=Files.createTempDirectory(docket,"action-");
        var verifier=ObservationStudy.verifier();
        var initial=Repair019.proof(path,spec,target,verifier,List.of(),8500,false);
        if(initial.fact()!=null) {
            var finding=new ActionResult(action,initial,null,initial);
            Storage015.commit(path.resolve("result.json"),finding);
            return finding;
        }
        Repair019.Proof proposed=null;
        if(action.lemma()!=null) proposed=Repair019.proof(path,spec,action.lemma(),verifier,List.of(),4000,false);
        var local=proposed==null||proposed.fact()==null?List.<Fact>of():List.of(proposed.fact());
        int remaining=Repair019.CAP-initial.work()-(proposed==null?0:proposed.work());
        var result=Repair019.proof(path,spec,target,verifier,local,remaining,true);
        var finding=new ActionResult(action,initial,proposed,result);
        Storage015.commit(path.resolve("result.json"),finding);
        return finding;
    }

    static void serve(Path root,int port) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),8);
        var projects=Files.createDirectories(root.resolveSibling(root.getFileName()+"-laboratory"));
        var ip="127.0.0.1:"+server.getAddress().getPort();
        var random=new byte[24];
        new SecureRandom().nextBytes(random);
        var token=HexFormat.of().formatHex(random);
        var worker=Executors.newSingleThreadExecutor();
        var queue=ConcurrentHashMap.<String>newKeySet();
        var jobs=new ConcurrentHashMap<String,Object>();
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.createContext("/", request->{
            try {
                String route=request.getRequestURI().getPath();
                boolean local=ip.equals(request.getRequestHeaders().getFirst("Host"));
                boolean get=request.getRequestMethod().equals("GET");
                if(!local) { response(request,421,"text/plain","Use the loopback address."); return; }
                if(get&&route.equals("/")) {
                    response(request,200,"text/html",PAGE.replace("__TOKEN__",token)); return;
                }
                if(get&&List.of("/observatory.html","/analysis.json").contains(route)) {
                    var path=root.resolve(route.substring(1));
                    if(Files.exists(path)) { response(request,200,route.endsWith("html")?"text/html":"application/json",Files.readString(path)); return; }
                }
                if(get&&route.matches("/campaign-[12]/(arithmetic|lists|trees)-factory-[0-3]/composition-[0-9]+/(certificate-[0-9]+/native|withheld-lemma)/Candidate[.]lean")) {
                    var path=root.resolve(route.substring(1));
                    if(Files.isRegularFile(path)&&path.toRealPath().startsWith(root)) {
                        response(request,200,"text/plain",Files.readString(path)); return;
                    }
                }
                if(get&&route.matches("/api/jobs/[0-9a-f]{24}")) {
                    String id=route.substring("/api/jobs/".length());
                    var job=jobs.get(id);
                    if(job!=null) { json(request,200,job); return; }
                }
                if(route.equals("/api/submit")&&request.getRequestMethod().equals("POST")) {
                    if(!token.equals(request.getRequestHeaders().getFirst("X-Genesis-Local")) ||
                        !("http://"+ip).equals(request.getRequestHeaders().getFirst("Origin"))) {
                        json(request,403,Map.of("error","Local request could not be authenticated.")); return;
                    }
                    var bytes=request.getRequestBody().readNBytes(8193);
                    if(bytes.length>8192) { json(request,413,Map.of("error","Submission too large.")); return; }
                    var body=JsonFiles.JSON.readTree(bytes);
                    if(!body.path("territory").isTextual()||!body.path("proposition").isTextual()||!body.path("memory").isBoolean())
                        throw new IllegalArgumentException("Expected a typed submission and explicit memory policy");
                    String territory=body.required("territory").asText();
                    String goal=body.required("proposition").asText();
                    boolean use=body.required("memory").asBoolean();
                    Theory018.parse(World020.spec(territory,4),goal);
                    if(queue.size()>=4) { json(request,429,Map.of("error","Research queue is full.")); return; }
                    String id=Experiment.digest(territory+"/"+goal+"/"+System.nanoTime()).substring(0,24);
                    queue.add(id);
                    jobs.put(id,Map.of("status","RUNNING"));
                    worker.submit(()-> {
                        try { jobs.put(id,Map.of("status","FINISHED","result",submit(projects,territory,goal,use))); }
                        catch(Exception problem) { jobs.put(id,Map.of("status","ERROR","message","The campaign could not finish."));
                            System.err.println(id+" "+problem); }
                        finally { queue.remove(id); }
                    });
                    json(request,202,Map.of("job",id)); return;
                }
                json(request,404,Map.of("error","No such resource."));
            } catch(IllegalArgumentException|IOException invalid) {
                json(request,400,Map.of("error","Invalid or unsupported typed submission."));
            } finally { request.close(); }
        });
        server.start();
        System.out.println("Genesis Learning Factory Laboratory at http://"+ip);
    }
    private static void json(HttpExchange r,int status,Object payload) throws IOException {
        response(r,status,"application/json",JsonFiles.JSON.writeValueAsString(payload));
    }
    private static void response(HttpExchange r,int status,String format,String text) throws IOException {
        var bytes=text.getBytes(StandardCharsets.UTF_8);
        r.getResponseHeaders().set("Content-Type",format+"; charset=utf-8");
        r.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        r.getResponseHeaders().set("Content-Security-Policy",
            "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'");
        r.sendResponseHeaders(status,bytes.length);
        try(var out=r.getResponseBody()) { out.write(bytes); }
    }

    private static final String PAGE = """
        <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Genesis Mathematical Learning Factory</title>
        <style>
        body{max-width:65rem;margin:auto;padding:2rem;color:#153a34;background:#eff6f2;font:1rem/1.5 system-ui}
        h1{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;line-height:1.04}
        section{background:white;border:1px solid #becdca;border-radius:.7rem;padding:1.2rem} a{color:#145957}
        label{display:block;margin:.6rem 0} textarea{display:block;width:95%;font:inherit}button{padding:.5rem .85rem}
        li{margin:.5rem 0} code{overflow-wrap:anywhere}
        </style>
        <header><p>Genesis Observatory · v0.20</p><h1>Mathematical Learning Factory</h1>
        <p><a href="/observatory.html">Collection and withholding results</a></p></header>
        <main><section><h2>Submit a typed conjecture</h2>
        <label>Territory <select id="territory"><option>arithmetic</option><option>lists</option><option>trees</option></select></label>
        <label>Restricted Lean proposition <textarea id="goal" rows="4">∀ (a : U), plus a U.z = a</textarea></label>
        <label><input id="memory" type="checkbox"> Use and retain verified external project knowledge</label>
        <p>Model weights are frozen. External projects are isolated from the factory corpus.</p>
        <button id="submit">Run proof and repair</button><p id="status" role="status"></p><ol id="interventions"></ol></section></main>
        <script>
        const token='__TOKEN__', el=id=>document.getElementById(id);
        const pause=()=>new Promise(resolve=>setTimeout(resolve,300));
        function label(attempt) {
          return attempt.proposal.diagnosis+' · '+attempt.proposal.intervention+' · '+
            (attempt.proof?.status || attempt.screening?.status || 'strategy change');
        }
        el('submit').onclick=async()=>{
          el('submit').disabled=true;el('interventions').replaceChildren();el('status').textContent='Checking the typed goal.';
          try{
            const res=await fetch('/api/submit',{method:'POST',headers:{'X-Genesis-Local':token,'Content-Type':'application/json'},
              body:JSON.stringify({territory:el('territory').value,proposition:el('goal').value,memory:el('memory').checked})});
            const data=await res.json(); if(!res.ok) throw Error(data.error);
            for(;;){
              await pause();const job=await (await fetch('/api/jobs/'+data.job)).json();
              if(job.status==='RUNNING'){el('status').textContent='Searching for a proof or a repair.';continue;}
              if(job.status!=='FINISHED')throw Error(job.message||'Campaign unavailable.');
              const x=job.result.proof;el('status').textContent=x.outcome+' · project '+job.result.id;
              for(const i of x.interventions){const li=document.createElement('li');li.textContent=label(i);el('interventions').append(li);}
              break;
            }
          }catch(error){el('status').textContent=error.message;}finally{el('submit').disabled=false;}
        };
        </script></html>
        """;
    private Research020() {}
}
