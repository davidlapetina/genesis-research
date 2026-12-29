package genesis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

/** Finite experiments. The discovery interfaces do not carry the generator's latent coordinates. */
final class G2Universe {
    static final int ACTIONS=2, CHANNELS=2, CAP=50_000;
    record Tables(int[][] step,int[][] view) implements Instrument {
        @Override public int size() { return view.length; }
        @Override public int move(int s,int a,Meter m) { m.tick();return step[s][a]; }
        @Override public int observe(int s,int c,Meter m) { m.tick();return view[s][c]; }
    }
    interface Instrument {
        int size();
        int move(int state,int action,Meter meter);
        int observe(int state,int channel,Meter meter);
    }
    record World(String regime,long seed,Tables tables) {}
    record Probe(List<Integer> word,int channel) {
        Probe { word=List.copyOf(word); }
        Probe before(int action) {
            var next=new ArrayList<Integer>();
            next.add(action);next.addAll(word);
            return new Probe(next,channel);
        }
    }
    record Witness(int left,int right,Probe probe,int leftValue,int rightValue) {}
    record Partition(int[] code,Tables tables,List<Probe> probes,List<Witness> rejected,int work,String status) {
        boolean usable() { return status.equals("STABLE"); }
        boolean strict() { return usable()&&tables.size()>1&&tables.size()<code.length; }
    }
    record Query(int id,int round,int left,int right,List<Integer> prefix,int channel) {}
    record Pair(int left,int right) {}
    record Closure(List<Pair> pairs,Tables tables,int mismatch) {}
    static final class Limit extends RuntimeException {}
    static final class Meter {
        int spent;
        void tick() { if(spent==CAP) throw new Limit();spent++; }
    }

    static World generate(long seed,int a,int b,int c) {
        var random=new Random(seed);
        int n=a*b*c;
        var step=new int[n][ACTIONS];
        var view=new int[n][CHANNELS];
        if(b==1&&c==1) {
            for(int i=0;i<n;i++) {
                for(int op=0;op<ACTIONS;op++) step[i][op]=random.nextInt(n);
                for(int ch=0;ch<CHANNELS;ch++) view[i][ch]=random.nextInt(2);
            }
            return new World("unrestricted",seed,new Tables(step,view));
        }
        var aStep=new int[a][ACTIONS];
        var bStep=new int[a*b][ACTIONS];
        var aView=new int[a];
        var bView=new int[b];
        for(int i=0;i<a;i++) {
            aView[i]=random.nextInt(2);
            for(int op=0;op<ACTIONS;op++) aStep[i][op]=random.nextInt(a);
        }
        for(int i=0;i<b;i++) bView[i]=random.nextInt(2);
        for(int i=0;i<a*b;i++) for(int op=0;op<ACTIONS;op++) bStep[i][op]=random.nextInt(b);
        var perm=new ArrayList<Integer>();
        for(int i=0;i<n;i++) perm.add(i);
        java.util.Collections.shuffle(perm,random);
        for(int x=0;x<a;x++) for(int y=0;y<b;y++) for(int z=0;z<c;z++) {
            int id=perm.get((x*b+y)*c+z);
            view[id][0]=aView[x];view[id][1]=bView[y];
            for(int op=0;op<ACTIONS;op++) step[id][op]=perm.get((aStep[x][op]*b+bStep[x*b+y][op])*c+random.nextInt(c));
        }
        return new World("permuted-lift",seed,new Tables(step,view));
    }

    static List<Query> queries(int n,long seed,int round) {
        var random=new Random(seed+round*84371L);
        var ids=new LinkedHashSet<List<Integer>>();
        var result=new ArrayList<Query>();
        while(result.size()<12) {
            int a=random.nextInt(n),b=random.nextInt(n);
            if(a==b) continue;
            var word=new ArrayList<Integer>();
            int length=random.nextInt(4);
            for(int i=0;i<length;i++) word.add(random.nextInt(ACTIONS));
            int channel=round==1?random.nextInt(CHANNELS):0;
            var key=new ArrayList<>(List.of(Math.min(a,b),Math.max(a,b),channel));
            key.addAll(word);
            if(ids.add(key)) result.add(new Query(result.size(),round,a,b,List.copyOf(word),channel));
        }
        return List.copyOf(result);
    }

    static int run(Instrument src,int state,List<Integer> word,Meter meter) {
        for(int a:word) state=src.move(state,a,meter);
        return state;
    }

    static int probe(Instrument src,int state,Probe p,Meter meter) {
        return src.observe(run(src,state,p.word(),meter),p.channel(),meter);
    }

    static Partition refine(Instrument src,List<Integer> scope,boolean random,long seed) {
        var m=new Meter();
        var features=new ArrayList<Probe>();
        var rejected=new ArrayList<Witness>();
        features.add(new Probe(List.of(),scope.getFirst()));
        if(random) {
            var rng=new Random(seed);
            for(int i=0;i<5;i++) {
                var word=new ArrayList<Integer>();
                for(int j=rng.nextInt(4);j>0;j--) word.add(rng.nextInt(ACTIONS));
                var p=new Probe(word,scope.get(rng.nextInt(scope.size())));
                if(!features.contains(p)) features.add(p);
            }
        }
        try {
            for(int round=0;round<=src.size();round++) {
                var code=classify(src,features,m);
                var mismatch=collision(src,code,features,scope,m);
                if(mismatch==null) return new Partition(code,quotient(src,code,scope,m),List.copyOf(features),
                    List.copyOf(rejected),m.spent,"STABLE");
                rejected.add(mismatch);
                if(random) return failed(features,rejected,m,"REFUTED");
                if(features.contains(mismatch.probe())) throw new IllegalStateException("Ineffective refinement");
                features.add(mismatch.probe());
            }
        } catch(Limit cap) {
            return failed(features,rejected,m,"CENSORED");
        }
        throw new IllegalStateException("Refinement did not terminate");
    }

    static Partition exact(Instrument src,List<Integer> scope) {
        var m=new Meter();
        try {
            int[] classes=new int[src.size()];
            while(true) {
                var map=new LinkedHashMap<List<Integer>,Integer>();
                var next=new int[src.size()];
                for(int s=0;s<src.size();s++) {
                    var key=new ArrayList<Integer>();
                    for(int ch:scope) key.add(src.observe(s,ch,m));
                    for(int a=0;a<ACTIONS;a++) key.add(classes[src.move(s,a,m)]);
                    next[s]=map.computeIfAbsent(key,ignored->map.size());
                }
                if(Arrays.equals(next,classes)) return new Partition(next,quotient(src,next,scope,m),List.of(),List.of(),m.spent,"STABLE");
                classes=next;
            }
        } catch(Limit cap) {
            return failed(List.of(),List.of(),m,"CENSORED");
        }
    }

    private static Partition failed(List<Probe> features,List<Witness> rejected,Meter m,String status) {
        return new Partition(null,null,List.copyOf(features),List.copyOf(rejected),m.spent,status);
    }

    private static int[] classify(Instrument src,List<Probe> features,Meter m) {
        var map=new LinkedHashMap<List<Integer>,Integer>();
        var code=new int[src.size()];
        for(int s=0;s<src.size();s++) {
            var key=new ArrayList<Integer>();
            for(var p:features) key.add(probe(src,s,p,m));
            code[s]=map.computeIfAbsent(key,ignored->map.size());
        }
        return code;
    }

    private static Witness collision(Instrument src,int[] code,List<Probe> features,List<Integer> scope,Meter m) {
        var reps=representatives(code);
        for(int s=0;s<src.size();s++) {
            int ref=reps[code[s]];
            m.tick();
            if(s==ref) continue;
            for(int ch:scope) {
                int x=src.observe(s,ch,m),y=src.observe(ref,ch,m);
                if(x!=y) return new Witness(s,ref,new Probe(List.of(),ch),x,y);
            }
            for(int a=0;a<ACTIONS;a++) {
                int dest=src.move(s,a,m), other=src.move(ref,a,m);
                if(code[dest]==code[other]) continue;
                for(var p:features) {
                    int x=probe(src,dest,p,m),y=probe(src,other,p,m);
                    if(x!=y) return new Witness(s,ref,p.before(a),x,y);
                }
                throw new IllegalStateException("Distinct code without distinguishing probe");
            }
        }
        return null;
    }

    private static Tables quotient(Instrument src,int[] code,List<Integer> scope,Meter m) {
        var reps=representatives(code);
        var step=new int[reps.length][ACTIONS];
        var view=new int[reps.length][CHANNELS];
        for(int i=0;i<reps.length;i++) {
            for(int op=0;op<ACTIONS;op++) step[i][op]=code[src.move(reps[i],op,m)];
            for(int ch:scope) view[i][ch]=src.observe(reps[i],ch,m);
        }
        return new Tables(step,view);
    }

    private static int[] representatives(int[] code) {
        int n=Arrays.stream(code).max().orElseThrow()+1;
        var reps=new int[n];
        Arrays.fill(reps,-1);
        for(int i=0;i<code.length;i++) if(reps[code[i]]==-1) reps[code[i]]=i;
        return reps;
    }

    static Instrument expanded(Tables raw,Partition acquired) {
        var reps=representatives(acquired.code());
        return new Instrument() {
            @Override public int size() { return reps.length; }
            @Override public int move(int state,int action,Meter m) {
                int object=raw.move(reps[state],action,m);
                for(int i=0;i<reps.length;i++) {
                    m.tick();
                    boolean equal=true;
                    for(var p:acquired.probes()) if(probe(raw,object,p,m)!=probe(raw,reps[i],p,m)) {
                        equal=false; break;
                    }
                    if(equal) return i;
                }
                throw new IllegalStateException("Expanded lookup disagrees with certified map");
            }
            @Override public int observe(int state,int channel,Meter m) { return raw.observe(reps[state],channel,m); }
        };
    }

    static Closure pairs(Tables raw,Pair initial,int channel,Meter m) {
        var pairs=new ArrayList<Pair>();
        var ids=new LinkedHashMap<Pair,Integer>();
        var queue=new ArrayDeque<Pair>();
        pairs.add(initial);ids.put(initial,0);queue.add(initial);
        var step=new ArrayList<int[]>();
        var view=new ArrayList<int[]>();
        while(!queue.isEmpty()) {
            var p=queue.remove();
            int left=raw.observe(p.left(),channel,m),right=raw.observe(p.right(),channel,m);
            if(left!=right) return new Closure(List.copyOf(pairs),null,ids.get(p));
            var bits=new int[CHANNELS];
            bits[channel]=left;view.add(bits);
            var row=new int[ACTIONS];
            for(int a=0;a<ACTIONS;a++) {
                var next=new Pair(raw.move(p.left(),a,m),raw.move(p.right(),a,m));
                Integer id=ids.get(next);
                if(id==null) {
                    id=pairs.size();
                    pairs.add(next);ids.put(next,id);queue.add(next);
                }
                row[a]=id;
            }
            step.add(row);
        }
        return new Closure(List.copyOf(pairs),new Tables(step.toArray(int[][]::new),view.toArray(int[][]::new)),-1);
    }

    private G2Universe() {}
}
