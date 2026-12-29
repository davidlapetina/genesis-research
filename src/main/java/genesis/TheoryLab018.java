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

/** Loopback theory lab. External projects are isolated from the endogenous campaign. */
final class TheoryLab018 {
    static void serve(Path home,int port) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),12);
        var worker=Executors.newSingleThreadExecutor();
        var pending=ConcurrentHashMap.<String>newKeySet();
        var errors=new ConcurrentHashMap<String,String>();
        var random=new byte[24];
        new SecureRandom().nextBytes(random);
        String token=HexFormat.of().formatHex(random);
        String host="127.0.0.1:"+server.getAddress().getPort();
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.createContext("/", exchange-> {
            try {
                String route=exchange.getRequestURI().getPath();
                boolean get=exchange.getRequestMethod().equals("GET");
                if(!host.equals(exchange.getRequestHeaders().getFirst("Host"))) {
                    send(exchange,421,Map.of("error","Use the displayed loopback address.")); return;
                }
                if(get && route.equals("/")) {
                    reply(exchange,200,"text/html; charset=utf-8",PAGE.replace("__TOKEN__",token)); return;
                }
                if(!get && (!exchange.getRequestMethod().equals("POST") ||
                    !("http://"+host).equals(exchange.getRequestHeaders().getFirst("Origin")) ||
                    !token.equals(exchange.getRequestHeaders().getFirst("X-Genesis-Local")))) {
                    send(exchange,403,Map.of("error","The local request did not authenticate.")); return;
                }
                if(!get && route.equals("/api/projects")) {
                    if(pending.size()>=4) { send(exchange,429,Map.of("error","Four projects are queued or running.")); return; }
                    var bytes=exchange.getRequestBody().readNBytes(8193);
                    if(bytes.length>8192) { send(exchange,413,Map.of("error","Submission exceeds 8 KiB.")); return; }
                    var request=JsonFiles.JSON.readTree(bytes);
                    var territory=request.path("territory");
                    var proposition=request.path("proposition");
                    var seed=request.path("seed");
                    boolean submission=proposition.isTextual() && (seed.isMissingNode() || seed.isNull());
                    boolean challenge=(proposition.isMissingNode() || proposition.isNull()) &&
                        seed.isIntegralNumber() && seed.canConvertToLong();
                    if(!territory.isTextual() || !(submission || challenge))
                        throw new IllegalArgumentException("Supply either a proposition or an endogenous seed");
                    String id=Campaign018.prepare(home,territory.asText(),submission?proposition.asText():null,
                        challenge?seed.asLong():null);
                    if(pending.add(id)) worker.submit(()-> {
                        try { errors.remove(id); Campaign018.solve(home,id); }
                        catch(Exception problem) { errors.put(id,"The research task stopped. Its artifacts were retained.");
                            System.err.println(id+" "+problem); }
                        finally { pending.remove(id); }
                    });
                    send(exchange,202,Map.of("project",id)); return;
                }
                if(get && route.startsWith("/api/project/")) {
                    var path=route.substring("/api/project/".length()).split("/");
                    if(path.length!=2 && path.length!=4) throw new IllegalArgumentException("Invalid route");
                    String id=path[0]+"/"+path[1];
                    var folder=Campaign018.folder(home,id);
                    if(!Files.isRegularFile(folder.resolve("problem.json"))) { send(exchange,404,Map.of("error","Unknown project.")); return; }
                    var result=folder.resolve("research/result.json");
                    if(path.length==4 && path[2].equals("certificate")) {
                        var state=JsonFiles.JSON.readValue(result.toFile(),Theory018.Resolution.class);
                        var row=state.attempts().get(Integer.parseInt(path[3]));
                        if(!row.status().equals("VERIFIED")) { send(exchange,404,Map.of("error","No verified certificate.")); return; }
                        var source=folder.resolve("research").resolve(row.source()).resolve("Candidate.lean").normalize();
                        if(!source.startsWith(folder)) throw new IllegalStateException("Certificate outside project");
                        Factory012.check(source,row.audit().sourceSha256());
                        reply(exchange,200,"text/plain; charset=utf-8",Files.readString(source)); return;
                    }
                    if(path.length!=2) { send(exchange,404,Map.of("error","Unknown route.")); return; }
                    send(exchange,200,Map.of("pending",pending.contains(id),"error",errors.getOrDefault(id,""),
                        "project",Study017.read(folder.resolve("problem.json")),
                        "result",Files.exists(result)?Study017.read(result):Map.of())); return;
                }
                send(exchange,404,Map.of("error","Unknown route."));
            } catch(IllegalArgumentException | IndexOutOfBoundsException error) {
                send(exchange,400,Map.of("error",error.getMessage()==null?"Invalid proposition or project.":error.getMessage()));
            } catch(IOException error) {
                send(exchange,400,Map.of("error","The request or its evidence could not be read."));
            } catch(Exception error) {
                send(exchange,500,Map.of("error","The research request could not be completed."));
            } finally { exchange.close(); }
        });
        server.start();
        System.out.println("Genesis Theory Laboratory at http://"+host);
    }
    private static void send(HttpExchange exchange,int status,Object payload) throws IOException {
        reply(exchange,status,"application/json; charset=utf-8",JsonFiles.JSON.writeValueAsString(payload));
    }
    private static void reply(HttpExchange exchange,int status,String mime,String body) throws IOException {
        var output=body.getBytes(StandardCharsets.UTF_8);
        var headers=exchange.getResponseHeaders();
        headers.set("Content-Type",mime);
        headers.set("X-Content-Type-Options","nosniff");
        headers.set("Cache-Control","no-store");
        headers.set("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status,output.length);
        try(var stream=exchange.getResponseBody()) { stream.write(output); }
    }

    private static final String PAGE = """
        <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Genesis Theory Laboratory</title>
        <style>
        body{max-width:65rem;margin:auto;padding:2rem;color:#153332;background:#eff6f2;font:1rem/1.5 system-ui}
        h1{font-size:clamp(2rem,4vw,3.8rem);line-height:1.05;letter-spacing:-.03em}
        main{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,25rem),1fr));gap:1rem}
        section{background:white;border:1px solid #becdca;padding:1.2rem;border-radius:.7rem}
        textarea,input,select,button{box-sizing:border-box;font:inherit;padding:.45rem;margin:.25rem 0;border-radius:.3rem}
        textarea,input{width:100%;border:1px solid #526d6a}label{display:block;margin-top:.7rem}
        button{background:#176361;color:white;border:0;margin-right:.35rem}a{color:#145957}pre{white-space:pre-wrap;overflow-wrap:anywhere}
        </style>
        <header><p>Genesis Observatory · v0.18</p><h1>Theory Laboratory</h1>
        <p>Investigate a conjecture with independent proof and countermodel searches.</p>
        <p><a href="http://127.0.0.1:8097/">Open the constructive Research Laboratory</a></p></header>
        <main><section><h2>Mathematical challenge</h2>
        <label for="territory">Territory</label><select id="territory"><option>arithmetic</option><option>lists</option><option>trees</option><option>algebra</option><option>relations</option><option>logic</option></select>
        <label for="goal">Restricted Lean proposition</label><textarea rows="4" id="goal">∀ (a : U), plus a U.z = a</textarea>
        <details><summary>Supported syntax</summary><p>Write explicit universal binders and saturated operations. Put equality premises in parentheses before →. The logic territory accepts an existential binder over U. Submissions use a separate external project namespace.</p>
        <p>Arithmetic and logic use plus and times. Lists add Seq.nil, Seq.cons, cat, rev, mapS and sumS. Trees add Tree.leaf, Tree.fork, mirror, flatten and sumT. Algebra and relations use Bit.lo, Bit.hi, flip, pick and either op or rel and chain.</p></details>
        <button id="submit">Submit proposition</button>
        <label for="seed">Endogenous challenge seed</label><input id="seed" type="number" value="180307">
        <button id="generate">Generate challenge</button></section>
        <section><h2>Evidence</h2><p id="status" role="status">No project selected.</p>
        <label for="project">Project path</label><input id="project" placeholder="endogenous/… or external/…">
        <button id="open">Open project</button><ol id="attempts"></ol></section></main>
        <script>
        const token='__TOKEN__', el=id=>document.getElementById(id);
        const endpoint=()=>'/api/project/'+el('project').value.split('/').map(encodeURIComponent).join('/');
        async function json(path,options){
          const response=await fetch(path,options), body=await response.json();
          if(!response.ok) throw Error(body.error);
          return body;
        }
        async function read(){
          if(!el('project').value) return;
          const path=endpoint(), data=await json(path);
          if(path!==endpoint()) return;
          history.replaceState(null,'','?project='+encodeURIComponent(el('project').value));
          el('status').textContent=data.error || (data.pending?'Prover and skeptic in progress.':
            data.result.status?data.project.provenance+' · '+data.result.status:'Project committed.');
          el('attempts').replaceChildren();
          (data.result.attempts||[]).forEach((a,i)=>{
            const item=document.createElement('li');
            item.textContent=a.role+' · '+a.status+(a.used.length?' · acquired dependencies '+a.used.join(', '):'');
            if(a.status==='VERIFIED'){
              const link=document.createElement('a'); link.href=path+'/certificate/'+i; link.textContent=' Lean certificate'; item.append(link);
            }
            el('attempts').append(item);
          });
        }
        async function action(fn){try{await fn();}catch(e){el('status').textContent=e.message;}}
        async function start(body){
          el('status').textContent='Preparing the project.';
          const result=await json('/api/projects',{method:'POST',headers:{'Content-Type':'application/json','X-Genesis-Local':token},body:JSON.stringify({territory:el('territory').value,...body})});
          el('project').value=result.project; await read();
        }
        el('open').onclick=()=>action(read);
        el('submit').onclick=()=>action(()=>start({proposition:el('goal').value}));
        el('generate').onclick=()=>action(()=>start({seed:Number(el('seed').value)}));
        el('project').value=new URLSearchParams(location.search).get('project')||'';
        action(read); setInterval(()=>action(read),2500);
        </script></html>
        """;

    private TheoryLab018() {}
}
