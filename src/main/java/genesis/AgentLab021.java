package genesis;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.function.Function;

/** An isolated loopback laboratory using the selected trained checkpoint. */
final class AgentLab021 {
    static void serve(Path run,int port,Function<int[],float[]> model) throws Exception {
        var root=run.toRealPath();
        var submissions=Files.createDirectories(root.resolveSibling(root.getFileName()+"-laboratory")).toRealPath();
        var verifier=ObservationStudy.verifier();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),12);
        var host="127.0.0.1:"+server.getAddress().getPort();
        var worker=Executors.newSingleThreadExecutor();
        var pending=ConcurrentHashMap.<String>newKeySet();
        var errors=new ConcurrentHashMap<String,String>();
        var random=new byte[24];
        new SecureRandom().nextBytes(random);
        var token=HexFormat.of().formatHex(random);
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.createContext("/", request->{
            try {
                String route=request.getRequestURI().getPath();
                boolean local=host.equals(request.getRequestHeaders().getFirst("Host"));
                boolean get=request.getRequestMethod().equals("GET");
                if(!local) {json(request,421,Map.of("error","Use the displayed loopback address."));return;}
                if(get&&route.equals("/")) {send(request,200,"text/html",PAGE.replace("__TOKEN__",token));return;}
                if(get&&route.equals("/observatory.html")&&Files.exists(root.resolve("observatory.html"))) {
                    send(request,200,"text/html",Files.readString(root.resolve("observatory.html")));return;
                }
                if(get&&route.equals("/analysis.json")&&Files.exists(root.resolve("analysis.json"))) {
                    send(request,200,"application/json",Files.readString(root.resolve("analysis.json")));return;
                }
                if(get&&route.matches("/assessment/development-(random|symbolic|untrained|trained|hybrid)-[a-z0-9-]+/[a-z0-9-]+/terminal-[0-9]+/native-[0-9]+/audit/Candidate[.]lean")) {
                    var source=root.resolve(route.substring(1)).toRealPath();
                    var docket=source.getParent().getParent().getParent().getParent();
                    if(source.startsWith(root)&&Files.isRegularFile(docket.resolve("trial.json"))) {
                        var trial=JsonFiles.JSON.readValue(docket.resolve("trial.json").toFile(),AgentEval021.Trial.class);
                        var proof=trial.result();
                        if(proof.status().equals("VERIFIED")&&source.equals(Path.of(proof.source()).toRealPath())) {
                            Factory012.check(source,proof.audit().sourceSha256());
                            send(request,200,"text/plain",Files.readString(source));return;
                        }
                    }
                    json(request,404,Map.of("error","No verified proof."));return;
                }
                if(get&&route.matches("/api/projects/[0-9a-f]{24}(/certificate)?")) {
                    var parts=route.split("/");
                    var id=parts[3];
                    var folder=submissions.resolve(id);
                    var spec=folder.resolve("problem.json");
                    var result=folder.resolve("result.json");
                    if(!Files.isRegularFile(spec)) {json(request,404,Map.of("error","Unknown project."));return;}
                    if(parts.length==5) {
                        if(!Files.exists(result)) {json(request,404,Map.of("error","No verified proof."));return;}
                        var r=JsonFiles.JSON.readValue(result.toFile(),AgentSearch021.Result.class);
                        if(!r.status().equals("VERIFIED")) {json(request,404,Map.of("error","No verified proof."));return;}
                        var lean=Path.of(r.source()).toRealPath();
                        if(!lean.startsWith(folder)) throw new IllegalStateException("Certificate outside project");
                        Factory012.check(lean,r.audit().sourceSha256());
                        send(request,200,"text/plain",Files.readString(lean));return;
                    }
                    json(request,200,Map.of("project",Study017.read(spec),"active",pending.contains(id),
                        "error",errors.getOrDefault(id,""),"result",Files.exists(result)?Study017.read(result):Map.of()));return;
                }
                if(route.equals("/api/projects")&&request.getRequestMethod().equals("POST")) {
                    if(!token.equals(request.getRequestHeaders().getFirst("X-Genesis-Local")) ||
                        !("http://"+host).equals(request.getRequestHeaders().getFirst("Origin"))) {
                        json(request,403,Map.of("error","Local request could not be authenticated."));return;
                    }
                    var bytes=request.getRequestBody().readNBytes(8193);
                    if(bytes.length>8192) {json(request,413,Map.of("error","Submission too large."));return;}
                    var body=JsonFiles.JSON.readTree(bytes);
                    var family=body.required("family").asText();
                    var approach=body.required("approach").asText();
                    if(!ProofFirst021.FAMILIES.contains(family)||!java.util.List.of("trained","hybrid").contains(approach))
                        throw new IllegalArgumentException("Invalid environment or strategy");
                    var world=ProofFirst021.world("external",family,219001);
                    var typed=ProofFirst021.make(world).spec();
                    var grammar=new Territory018.Spec("logic",typed.focus(),typed.ops(),typed.basis(),typed.rules());
                    var goal=Theory018.parse(grammar,body.required("goal").asText());
                    var id=Experiment.digest(family+"/"+approach+"/"+goal.lean()).substring(0,24);
                    if(pending.size()>=4) {json(request,429,Map.of("error","The local queue is full."));return;}
                    var folder=Files.createDirectories(submissions.resolve(id));
                    Study017.commitOrCompare(folder.resolve("problem.json"),Map.of("world",world,"goal",goal,"approach",approach,
                        "provenance","external","weightUpdates",false));
                    if(!Files.exists(folder.resolve("result.json"))&&pending.add(id)) worker.submit(()-> {
                        try {
                            errors.remove(id);
                            var result=AgentSearch021.search(typed,goal,java.util.List.of(),approach,model,folder,verifier,219181L);
                            Storage015.commit(folder.resolve("result.json"),result);
                        } catch(Exception failure) {errors.put(id,"The research task stopped. Its artifacts were retained.");
                            System.err.println(id+" "+failure);}
                        finally {pending.remove(id);}
                    });
                    json(request,202,Map.of("id",id));return;
                }
                json(request,404,Map.of("error","Unknown project or page."));
            } catch(IllegalArgumentException|IOException invalid) {
                json(request,400,Map.of("error","Invalid or unsupported typed submission."));
            } catch(Exception failure) {
                json(request,500,Map.of("error","The local project could not be completed."));
            } finally {request.close();}
        });
        server.start();
        System.out.println("Genesis Mathematical Agent Laboratory at http://"+host);
    }
    private static void json(HttpExchange r,int status,Object payload) throws IOException {
        send(r,status,"application/json",JsonFiles.JSON.writeValueAsString(payload));
    }
    private static void send(HttpExchange r,int status,String format,String text) throws IOException {
        var bytes=text.getBytes(StandardCharsets.UTF_8);
        r.getResponseHeaders().set("Content-Type",format+"; charset=utf-8");
        r.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        r.getResponseHeaders().set("Content-Security-Policy",
            "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'");
        r.sendResponseHeaders(status,bytes.length);
        try(var out=r.getResponseBody()) {out.write(bytes);}
    }

    private static final String PAGE = """
        <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Genesis Mathematical Agent</title>
        <style>
        body{max-width:66rem;margin:auto;padding:2rem;color:#153a34;background:#eff6f2;font:1rem/1.5 system-ui}
        h1{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;line-height:1.04}
        main{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,24rem),1fr));gap:1rem}
        section{background:white;border:1px solid #becdca;border-radius:.7rem;padding:1.2rem} a{color:#145957}
        label{display:block;margin:.55rem 0} textarea,input{box-sizing:border-box;width:100%;font:inherit}
        button,select{font:inherit}li{margin:.5rem 0}code{overflow-wrap:anywhere}
        </style>
        <header><p>Genesis Observatory · v0.21</p><h1>Mathematical Agent</h1>
        <p><a href="/observatory.html">Development benchmark and training results</a></p></header>
        <main><section><h2>Mathematical goal</h2>
        <label>Environment <select id="family"><option>list-fold</option><option>tree-fold</option><option>tree-map</option><option>unary</option></select></label>
        <label>Search <select id="approach"><option value="trained">Trained policy</option><option value="hybrid">Hybrid policy</option></select></label>
        <label>Restricted Lean proposition <textarea id="goal" rows="4">∀ (xs : Seq) (n : U), frontA xs n = frontB xs n</textarea></label>
        <p>The local project uses frozen weights. Submitted conjectures stay outside training.</p>
        <button id="submit">Run agent</button></section>
        <section><h2>Reasoning trajectory</h2><p id="status" role="status">No project selected.</p>
        <label>Project identifier <input id="project" autocomplete="off"></label><button id="open">Open</button>
        <p id="certificate"></p><ol id="actions"></ol></section></main>
        <script>
        const token='__TOKEN__', el=id=>document.getElementById(id);
        const example={'list-fold':'∀ (xs : Seq) (n : U), frontA xs n = frontB xs n',
          'tree-fold':'∀ (xs : Tree) (n : U), frontA xs n = frontB xs n',
          'tree-map':'∀ (xs : Tree), mirror (frontA xs) = frontB xs',
          unary:'∀ (n : U), plus n U.z = n'};
        el('family').onchange=()=>el('goal').value=example[el('family').value];
        async function json(url,opts){
          const res=await fetch(url,opts), data=await res.json();
          if(!res.ok)throw Error(data.error);
          return data;
        }
        async function read(){
          const id=el('project').value.trim();if(!id)return;
          const path='/api/projects/'+encodeURIComponent(id), d=await json(path);
          history.replaceState(null,'','?project='+encodeURIComponent(id));
          el('status').textContent=d.error || (d.active?'Agent is exploring proof branches.':d.result.status || 'Project committed.');
          el('actions').replaceChildren();el('certificate').replaceChildren();
          for(const row of d.result.decisions||[]){
            const li=document.createElement('li');
            li.textContent=row.action.kind+' · '+row.outcome+' · depth '+row.depth;el('actions').append(li);
          }
          if(d.result.status==='VERIFIED'){
            const a=document.createElement('a');a.textContent='Audited Lean certificate';a.href=path+'/certificate';el('certificate').append(a);
          }
        }
        async function action(fn){try{await fn();}catch(e){el('status').textContent=e.message;}}
        el('submit').onclick=()=>action(async()=>{
          const d=await json('/api/projects',{method:'POST',headers:{'Content-Type':'application/json','X-Genesis-Local':token},
            body:JSON.stringify({family:el('family').value,approach:el('approach').value,goal:el('goal').value})});
          el('project').value=d.id;await read();
        });
        el('open').onclick=()=>action(read);
        el('project').value=new URLSearchParams(location.search).get('project')||'';
        action(read);setInterval(()=>action(read),2000);
        </script></html>
        """;
    private AgentLab021() {}
}
