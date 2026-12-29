package genesis;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/** Loopback evidence view for the proof critic. */
final class RepairLab019 {
    static void serve(Path root,int port) throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),8);
        var host="127.0.0.1:"+server.getAddress().getPort();
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.createContext("/", request->{
            try {
                String route=request.getRequestURI().getPath();
                boolean local=host.equals(request.getRequestHeaders().getFirst("Host"))
                    && request.getRequestMethod().equals("GET");
                Path file=null;
                if(local && route.equals("/")) file=root.resolve("observatory.html");
                if(local && route.equals("/analysis.json")) file=root.resolve("analysis.json");
                if(local && route.matches("/lineages/(arithmetic|lists|trees)-[012]/(direct|untargeted|critic-withheld|persistent)/[0-7]/episode\\.json"))
                    file=root.resolve(route.substring(1));
                if(local && route.matches("/lineages/(arithmetic|lists|trees)-[012]/(direct|untargeted|critic-withheld|persistent)/[0-7]/certificate-[0-9]+/native/Candidate\\.lean"))
                    file=root.resolve(route.substring(1));
                byte[] contents;
                int status;
                String mime;
                if(file!=null && Files.isRegularFile(file) && file.toRealPath().startsWith(root)) {
                    status=200;
                    contents=Files.readAllBytes(file);
                    mime=route.equals("/")?"text/html; charset=utf-8":route.endsWith(".json")?"application/json":"text/plain; charset=utf-8";
                } else {
                    status=404;
                    contents="The requested evidence is unavailable.".getBytes(StandardCharsets.UTF_8);
                    mime="text/plain; charset=utf-8";
                }
                var headers=request.getResponseHeaders();
                headers.set("Content-Type",mime);
                headers.set("X-Content-Type-Options","nosniff");
                headers.set("Content-Security-Policy","default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'");
                request.sendResponseHeaders(status,contents.length);
                try(var stream=request.getResponseBody()) { stream.write(contents); }
            } finally { request.close(); }
        });
        server.start();
        System.out.println("Genesis Proof Repair Laboratory at http://"+host);
    }
    private RepairLab019() {}
}
