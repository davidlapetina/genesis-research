package genesis;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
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

/** Loopback-only interface for the Genesis research laboratory. */
public final class LabServer017 {
    public static void main(String[] args) throws Exception {
        serve(Path.of(args[0]), Integer.parseInt(args[1]), null);
    }

    public static void serve(Path home, int port, Function<int[],float[]> model) throws Exception {
        Lab017.registration();
        home = Files.createDirectories(home).toRealPath();
        var working = home;
        var nonce = new byte[24];
        new SecureRandom().nextBytes(nonce);
        var token = HexFormat.of().formatHex(nonce);
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),port), 8);
        var control = Executors.newSingleThreadExecutor();
        var active = ConcurrentHashMap.<String>newKeySet();
        var failures = new ConcurrentHashMap<String,String>();
        server.setExecutor(control);
        var research = Executors.newSingleThreadExecutor();
        var site = "127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/", exchange -> {
            try {
                String host = exchange.getRequestHeaders().getFirst("Host");
                if (!site.equals(host)) { json(exchange,421,Map.of("error","Use the loopback address shown by Genesis.")); return; }
                var route = exchange.getRequestURI().getPath();
                boolean reading = exchange.getRequestMethod().equals("GET");
                if (reading && route.equals("/")) {
                    send(exchange,200,"text/html; charset=utf-8",PAGE.replace("__TOKEN__",token)); return;
                }
                if (!reading) {
                    if (!exchange.getRequestMethod().equals("POST") ||
                        !token.equals(exchange.getRequestHeaders().getFirst("X-Genesis-Local")) ||
                        !("http://" + site).equals(exchange.getRequestHeaders().getFirst("Origin"))) {
                        json(exchange,403,Map.of("error","Local research request did not authenticate.")); return;
                    }
                }
                if (!reading && route.equals("/api/projects")) {
                    var bytes = exchange.getRequestBody().readNBytes(8193);
                    if (bytes.length > 8192) { json(exchange,413,Map.of("error","Goal submission exceeds 8 KiB.")); return; }
                    var request = JsonFiles.JSON.readValue(bytes,Lab017.Request.class);
                    json(exchange,201,Map.of("id",Lab017.submit(working,request))); return;
                }
                var parts = route.split("/");
                if (parts.length < 4 || !parts[1].equals("api") || !parts[2].equals("projects")) {
                    json(exchange,404,Map.of("error","Unknown laboratory route.")); return;
                }
                var id = parts[3];
                var folder = Lab017.job(working,id);
                if (!Files.isRegularFile(folder.resolve("project.json"))) {
                    json(exchange,404,Map.of("error","Unknown project.")); return;
                }
                if (reading && parts.length == 4) {
                    var raw = Lab017.events(working,id);
                    var paused = folder.resolve("control.json");
                    json(exchange,200,Map.of("project",Study017.read(folder.resolve("project.json")), "events",raw,
                        "paused",Files.exists(paused) && Study017.read(paused).required("paused").asBoolean(),
                        "active",active.contains(id), "error",failures.getOrDefault(id,""))); return;
                }
                if (reading && parts.length == 6 && parts[4].equals("certificate")) {
                    int round = Integer.parseInt(parts[5]);
                    var event = Lab017.events(working,id).get(round);
                    if (event.certificate().isEmpty()) { json(exchange,404,Map.of("error","No complete certificate for this round.")); return; }
                    var file = working.resolve(event.certificate()).normalize();
                    if (!file.startsWith(folder)) throw new IllegalStateException("Certificate outside its project");
                    Factory012.check(file,event.digest());
                    send(exchange,200,"text/plain; charset=utf-8",Files.readString(file)); return;
                }
                if (reading && parts.length == 6 && parts[4].equals("discovery")) {
                    int fact = Integer.parseInt(parts[5]);
                    var project = JsonFiles.JSON.readValue(folder.resolve("project.json").toFile(),Lab017.Project.class);
                    var entry = Lab017.load(working,project.basis()).stream()
                        .filter(row -> row.id() == fact && row.origin().equals(id)).findFirst();
                    if (entry.isEmpty()) { json(exchange,404,Map.of("error","Unknown verified discovery.")); return; }
                    var file = working.resolve(entry.get().source()).normalize();
                    if (!file.startsWith(working.resolve("memory"))) throw new IllegalStateException("Discovery outside memory");
                    send(exchange,200,"text/plain; charset=utf-8",Files.readString(file)); return;
                }
                if (!reading && parts.length == 5 && parts[4].equals("pause")) {
                    Lab017.pause(working,id,true); json(exchange,200,Map.of("paused",true)); return;
                }
                if (!reading && parts.length == 5 && parts[4].equals("run")) {
                    if (!active.add(id)) { json(exchange,409,Map.of("error","This project is running.")); return; }
                    Lab017.pause(working,id,false);
                    failures.remove(id);
                    research.submit(() -> {
                        try {
                            var project = JsonFiles.JSON.readValue(folder.resolve("project.json").toFile(),Lab017.Project.class);
                            for (int i = Lab017.events(working,id).size(); i < project.request().budget().rounds(); i++) {
                                var observed = Lab017.advance(working,id,model);
                                if (observed == null || observed.status().equals("VERIFIED")) break;
                            }
                        } catch (Exception problem) {
                            failures.put(id,"The research worker stopped. The committed rounds are still available.");
                            System.err.println("Research " + id + ": " + problem);
                        } finally { active.remove(id); }
                    });
                    json(exchange,202,Map.of("active",true)); return;
                }
                json(exchange,404,Map.of("error","Unknown laboratory route."));
            } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
                json(exchange,400,Map.of("error","Unsupported or malformed Genesis goal."));
            } catch (IOException error) {
                json(exchange,400,Map.of("error","The request could not be read or independently authenticated."));
            } catch (Exception error) {
                json(exchange,500,Map.of("error","The research request could not be completed."));
            } finally { exchange.close(); }
        });
        server.start();
        System.out.println("Genesis Research Laboratory at http://" + site);
    }

    private static void json(HttpExchange exchange, int status, Object body) throws IOException {
        send(exchange,status,"application/json; charset=utf-8",JsonFiles.JSON.writeValueAsString(body));
    }

    private static void send(HttpExchange exchange, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type",type);
        exchange.getResponseHeaders().set("X-Content-Type-Options","nosniff");
        exchange.getResponseHeaders().set("Cache-Control","no-store");
        exchange.getResponseHeaders().set("Content-Security-Policy",
            "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status,bytes.length);
        try (var stream = exchange.getResponseBody()) { stream.write(bytes); }
    }

    private static final String PAGE = """
        <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Genesis Research Laboratory</title>
        <style>
        body{max-width:70rem;margin:auto;padding:2rem;color:#173235;background:#f1f7f5;font:1rem/1.5 system-ui,sans-serif}
        h1{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;margin:.2rem 0}main{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,24rem),1fr));gap:1rem}
        section{background:white;border:1px solid #becdca;border-radius:.75rem;padding:1.2rem}label{display:block;margin:.75rem 0 .25rem}
        textarea,input,select{box-sizing:border-box;max-width:100%;font:inherit;border:1px solid #586f70;border-radius:.35rem;padding:.45rem;background:white;color:#173235}
        textarea{width:100%;font-family:monospace}button{background:#176361;color:white;border:0;border-radius:.4rem;padding:.55rem .85rem;font:inherit;margin:.5rem .3rem .1rem 0}
        button:focus-visible,a:focus-visible{outline:2px solid #ae551c;outline-offset:3px}pre{white-space:pre-wrap;overflow-wrap:anywhere;font-size:.85rem}li{margin:.65rem 0}a{color:#145957}
        </style>
        <header><p>Genesis Observatory · v0.17</p><h1>Research Laboratory</h1><p>Submit a typed Genesis goal and inspect independently checked results.</p></header>
        <main><section><h2>Mathematical goal</h2><form>
        <label for=goal>Genesis prefix proposition</label><textarea id=goal rows=5 required>SOME_T EQ MF2 V0 U1 U0</textarea>
        <details><summary>Supported syntax</summary><p>Use EQ, AND, IMP, ALL_U, ALL_T, SOME_U, SOME_T, variables V0 to V7, constructors U0, U1, T0, T1, and the operations in your selected environment. The default observer goal asks for a tree with one recursive step.</p></details>
        <label for=world>Environment</label><select id=world><option value=observers>Recursive observers</option><option value=fold>Fold</option><option value=mixed>Mixed</option></select>
        <label for=profile>Observer parameters or world number</label><input id=profile value="0,1,0,0" required>
        <label for=mode>Research strategy</label><select id=mode><option value=directed>Goal-directed construction</option><option value=memory>With verified memory</option><option value=symbolic>Symbolic proof search</option><option value=neural>Neural proof search</option><option value=exploration>Untargeted exploration</option></select>
        <label for=rounds>Maximum rounds</label><input id=rounds type=number min=1 max=16 value=3 required>
        <label for=millis>Search milliseconds per round</label><input id=millis type=number min=1 max=30000 value=1800 required>
        <details><summary>Additional resource limits</summary>
        <label for=inspections>Inference inspections per round</label><input id=inspections type=number min=1 max=25000 value=2600 required>
        <label for=candidates>Constructed candidates per round</label><input id=candidates type=number min=1 max=1024 value=128 required>
        <label for=native>Lean timeout per verification</label><input id=native type=number min=1000 max=90000 value=90000 required>
        </details>
        <p><button>Create project</button></p></form></section>
        <section><h2>Discovery activity</h2><p id=status role=status aria-live=polite>No project selected.</p>
        <label for=project>Project ID</label><input id=project autocomplete=off>
        <p><button id=open type=button>Open</button><button id=run type=button>Run or resume</button><button id=pause type=button>Pause</button></p>
        <ol id=events></ol></section></main>
        <script>
        const token='__TOKEN__', find=id=>document.getElementById(id);
        const base=()=>'/api/projects/'+encodeURIComponent(find('project').value.trim());
        const observerProfile=find('profile').value;
        const openDetails=new Set();
        find('world').onchange=()=>{
          find('profile').value=find('world').value==='observers'?observerProfile:'0';
        };
        async function call(path,body) {
          const opts=body===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json','X-Genesis-Local':token},body:JSON.stringify(body)};
          const response=await fetch(path,opts), data=await response.json();
          if(!response.ok) throw Error(data.error);
          return data;
        }
        async function read() {
          if(!find('project').value.trim()) return;
          const route=base(), state=await call(route);
          if(route!==base()) return;
          history.replaceState(null,'','?project='+state.project.id);
          find('status').textContent=state.error || (state.paused?'Paused at a round boundary.':state.active?'Research in progress.':'Committed rounds: '+state.events.length);
          find('events').replaceChildren();
          for(const row of state.events) {
            const item=document.createElement('li'), title=document.createElement('strong');
            title.textContent='Round '+(row.round+1)+' · '+row.status+' · '+row.obstacle; item.append(title);
            const summary=document.createElement('p');
            summary.textContent=row.subgoals.length+' subgoals · '+row.proposals.length+' constructions · '+row.admitted.length+' admitted facts · '+row.inspections+' inspections'; item.append(summary);
            const detail=document.createElement('details'), label=document.createElement('summary'), payload=document.createElement('pre');
            const detailId=state.project.id+'/'+row.round;
            detail.open=openDetails.has(detailId);
            detail.ontoggle=()=>detail.open?openDetails.add(detailId):openDetails.delete(detailId);
            label.textContent='Inspect proof state and discoveries'; payload.textContent=JSON.stringify({subgoals:row.subgoals,proposals:row.proposals,admitted:row.admitted,used:row.used,rewardEvidence:row.rewardEvidence},null,2);
            detail.append(label,payload); item.append(detail);
            if(row.certificate) {const link=document.createElement('a');link.textContent='Audited Lean proof';link.href=route+'/certificate/'+row.round;item.append(link);}
            for(const fact of row.admitted) {
              const record=document.createElement('p'), link=document.createElement('a');
              link.textContent='Verified discovery '+fact;link.href=route+'/discovery/'+fact;record.append(link);item.append(record);
            }
            find('events').append(item);
          }
        }
        async function action(fn){try{await fn();}catch(e){find('status').textContent=e.message;}}
        document.querySelector('form').addEventListener('submit',e=>{e.preventDefault();action(async()=>{
          const number=id=>Number(find(id).value);
          const budget={rounds:number('rounds'),searchMillis:number('millis'),inspections:number('inspections'),
            candidates:number('candidates'),nativeMillis:number('native')};
          const row=await call('/api/projects',{words:find('goal').value,environment:find('world').value,
            profile:find('profile').value.split(',').map(Number),mode:find('mode').value,seed:172103,budget});
          find('project').value=row.id;await read();
        });});
        find('open').onclick=()=>action(read);
        find('run').onclick=()=>action(async()=>{await call(base()+'/run',{});await read();});
        find('pause').onclick=()=>action(async()=>{await call(base()+'/pause',{});await read();});
        find('project').value=new URLSearchParams(location.search).get('project')||'';
        action(read);
        setInterval(()=>{if(find('project').value.trim()) action(read);},3000);
        </script></html>
        """;

    private LabServer017() {}
}
