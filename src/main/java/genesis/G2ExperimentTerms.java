package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Typed Boolean terms, generated worlds, and a bounded untrusted symbolic equivalence control. */
final class G2ExperimentTerms {
    enum Op { ZERO, ONE, VARIABLE, NOT, AND, OR }
    record Expr(Op op,int index,Expr left,Expr right) {
        int size() { return 1+(left==null?0:left.size())+(right==null?0:right.size()); }
        String lean() {
            return switch(op) {
                case ZERO -> "TrialBit.lo";
                case ONE -> "TrialBit.hi";
                case VARIABLE -> "x"+index;
                case NOT -> "(trialNot "+left.lean()+")";
                case AND,OR -> "("+symbol(op)+" "+left.lean()+" "+right.lean()+")";
            };
        }
        Expr replace(Expr target,Expr value) {
            if(equals(target)) return value;
            if(left==null) return this;
            var a=left.replace(target,value);var b=right==null?null:right.replace(target,value);
            return a.equals(left)&&java.util.Objects.equals(b,right)?this:new Expr(op,index,a,b);
        }
        List<Expr> nodes() {
            var set=new LinkedHashSet<Expr>();
            collect(set);
            return List.copyOf(set);
        }
        void collect(LinkedHashSet<Expr> terms) {
            if(!terms.add(this)) return;
            if(left!=null) left.collect(terms);
            if(right!=null) right.collect(terms);
        }
        boolean eval(long assignment,Counter meter) {
            meter.tick();
            return switch(op) {
                case ZERO -> false;
                case ONE -> true;
                case VARIABLE -> ((assignment >>> index)&1)!=0;
                case NOT -> !left.eval(assignment,meter);
                case AND -> left.eval(assignment,meter)&right.eval(assignment,meter);
                case OR -> left.eval(assignment,meter)|right.eval(assignment,meter);
            };
        }
        boolean demand(long assignment,Counter meter,Map<Expr,Boolean> cache) {
            meter.tick();
            var stored=cache.get(this);
            if(stored!=null) return stored;
            boolean value=switch(op) {
                case ZERO -> false;
                case ONE -> true;
                case VARIABLE -> ((assignment >>> index)&1)!=0;
                case NOT -> !left.demand(assignment,meter,cache);
                case AND -> left.demand(assignment,meter,cache)&&right.demand(assignment,meter,cache);
                case OR -> left.demand(assignment,meter,cache)||right.demand(assignment,meter,cache);
            };
            cache.put(this,value);
            return value;
        }
    }
    record Hypothesis(String kind,Expr expression,int savings) {}
    record World(long seed,int width,String generator,Expr expression) {}
    record Wrapped(Op op,Expr guard,boolean reverse,long assignment) {
        Expr apply(Expr value) { return reverse?gate(op,guard,value):gate(op,value,guard); }
        String context() { return "(fun hole => ("+symbol(op)+" "+(reverse?guard.lean()+" hole":"hole "+guard.lean())+"))"; }
    }
    record Docket(World world,List<Hypothesis> proposals,List<Long> pool,List<Wrapped> followup,
                  List<Hypothesis> subsequent,List<Long> subsequentPool) {}
    static final class Limit extends RuntimeException {}
    static final class Counter {
        final int cap;
        int n;
        Counter(int cap) { this.cap=cap; }
        void tick() { if(n>=cap) throw new Limit();n++; }
    }
    static final Expr ZERO=new Expr(Op.ZERO,0,null,null),ONE=new Expr(Op.ONE,0,null,null);

    static Expr variable(int i) { return new Expr(Op.VARIABLE,i,null,null); }
    static Expr gate(Op op,Expr a,Expr b) {
        if(op==Op.NOT&&a!=null&&b==null||((op==Op.AND||op==Op.OR)&&a!=null&&b!=null)) return new Expr(op,0,a,b);
        throw new IllegalArgumentException("Invalid circuit production");
    }
    static String symbol(Op op) {
        return switch(op) {case AND -> "trialAnd";case OR -> "trialOr";default -> throw new IllegalArgumentException();};
    }

    static Docket docket(long seed,int width,boolean clauses) {
        var random=new Random(seed);
        var order=new ArrayList<Integer>();
        for(int i=0;i<width;i++) order.add(i);
        java.util.Collections.shuffle(order,random);
        Expr root=clauses?clauses(width,order,random):reconvergent(width,order,random);
        var world=new World(seed,width,clauses?"overlapping-clauses":"reconvergent-gates",root);
        var tasks=new ArrayList<Wrapped>();
        var next=new Random(seed*83047+157);
        for(int i=0;i<8;i++) {
            var guard=gate(next.nextBoolean()?Op.AND:Op.OR,
                literal(next.nextInt(width),next),literal(next.nextInt(width),next));
            tasks.add(new Wrapped(next.nextBoolean()?Op.AND:Op.OR,guard,next.nextBoolean(),bits(next,width)));
        }
        return new Docket(world,proposals(root,width),assignments(seed*6511,width,24),List.copyOf(tasks),
            proposals(tasks.getFirst().apply(root),width),assignments(seed*76417,width,24));
    }

    private static Expr clauses(int width,List<Integer> order,Random random) {
        var terms=new ArrayList<Expr>();
        for(int i=0;i<width;i+=3) {
            Expr c=literal(order.get(i),random);
            for(int j=1;j<3;j++) c=gate(Op.OR,c,literal(order.get((i+j)%width),random));
            terms.add(c);
        }
        for(int i=0;i<Math.max(4,width/3);i++) {
            var x=literal(random.nextInt(width),random);var y=literal(random.nextInt(width),random);
            var z=literal(random.nextInt(width),random);
            terms.add(gate(Op.OR,x,gate(Op.OR,y,z)));
        }
        return balanced(terms,Op.AND);
    }

    private static Expr reconvergent(int width,List<Integer> order,Random random) {
        var items=new ArrayList<Expr>();
        for(int i=0;i<width;i+=2)
            items.add(gate(random.nextBoolean()?Op.AND:Op.OR,literal(order.get(i),random),
                literal(order.get((i+1)%width),random)));
        var mid=new ArrayList<Expr>();
        while(items.size()>1) {
            var next=new ArrayList<Expr>();
            for(int i=0;i<items.size();i+=2) {
                if(i+1==items.size()) { next.add(items.get(i));continue; }
                var e=gate(random.nextBoolean()?Op.AND:Op.OR,items.get(i),items.get(i+1));
                next.add(e);mid.add(e);
            }
            items=next;
        }
        // Reuse is a production bias. Neither its validity nor its redundancy is specified.
        var root=items.getFirst();
        for(int i=0;i<Math.max(3,width/8);i++) {
            var a=mid.get(random.nextInt(mid.size()));
            var b=mid.get(random.nextInt(mid.size()));
            root=gate(random.nextBoolean()?Op.AND:Op.OR,root,gate(random.nextBoolean()?Op.AND:Op.OR,a,b));
        }
        return root;
    }

    private static Expr balanced(List<Expr> parts,Op op) {
        if(parts.size()==1) return parts.getFirst();
        int mid=parts.size()/2;
        return gate(op,balanced(parts.subList(0,mid),op),balanced(parts.subList(mid,parts.size()),op));
    }

    private static Expr literal(int i,Random random) { return random.nextBoolean()?variable(i):gate(Op.NOT,variable(i),null); }

    static List<Hypothesis> proposals(Expr source,int width) {
        var sets=new LinkedHashMap<String,LinkedHashMap<Expr,Hypothesis>>();
        for(var kind:List.of("contraction","constant-invariant","projection","composition","swap"))
            sets.put(kind,new LinkedHashMap<>());
        var nodes=source.nodes();
        for(var node:nodes) {
            if(node.left()==null) continue;
            put(sets,"contraction",source,source.replace(node,node.left()));
            if(node.right()!=null) {
                put(sets,"contraction",source,source.replace(node,node.right()));
                for(var left:List.of(node.left(),node.right())) if(left.left()!=null) {
                    var other=left.equals(node.left())?node.right():node.left();
                    put(sets,"composition",source,source.replace(node,gate(node.op(),left.left(),other)));
                }
            }
            put(sets,"constant-invariant",source,source.replace(node,ZERO));
            put(sets,"constant-invariant",source,source.replace(node,ONE));
        }
        for(int i=0;i<width;i++) {
            put(sets,"projection",source,source.replace(variable(i),ZERO));
            put(sets,"projection",source,source.replace(variable(i),ONE));
            int j=(i+1)%width;
            var swapped=source.replace(variable(i),variable(width)).replace(variable(j),variable(i)).replace(variable(width),variable(j));
            put(sets,"swap",source,swapped);
        }
        var unique=new LinkedHashMap<Expr,Hypothesis>();
        for(var values:sets.values()) values.values().stream().sorted(RANK).limit(12)
            .forEach(h->unique.putIfAbsent(h.expression(),h));
        return unique.values().stream().sorted(RANK).toList();
    }

    static final Comparator<Hypothesis> RANK=Comparator.comparingInt(Hypothesis::savings).reversed()
        .thenComparing(h->h.expression().lean());

    private static void put(Map<String,LinkedHashMap<Expr,Hypothesis>> sets,String kind,Expr src,Expr candidate) {
        var reduced=reduce(candidate);
        if(!reduced.equals(src)) sets.get(kind).putIfAbsent(reduced,new Hypothesis(kind,reduced,src.size()-reduced.size()));
    }

    /** Candidate simplification is a heuristic. All admitted identities are verified from original terms. */
    static Expr reduce(Expr term) {
        if(term.left()==null) return term;
        var a=reduce(term.left());
        if(term.op()==Op.NOT) {
            if(a.equals(ZERO)) return ONE;
            if(a.equals(ONE)) return ZERO;
            if(a.op()==Op.NOT) return a.left();
            return gate(Op.NOT,a,null);
        }
        var b=reduce(term.right());
        if(term.op()==Op.AND) {
            if(a.equals(ZERO)||b.equals(ZERO)) return ZERO;
            if(a.equals(ONE)) return b;
            if(b.equals(ONE)) return a;
        } else {
            if(a.equals(ONE)||b.equals(ONE)) return ONE;
            if(a.equals(ZERO)) return b;
            if(b.equals(ZERO)) return a;
        }
        if(a.equals(b)) return a;
        return gate(term.op(),a,b);
    }

    static List<Long> assignments(long seed,int width,int count) {
        var random=new Random(seed);
        var set=new LinkedHashSet<Long>();
        while(set.size()<count) set.add(bits(random,width));
        return List.copyOf(set);
    }

    private static long bits(Random r,int width) { return r.nextLong()&((1L<<width)-1); }

    /** Ordered reduced decision diagrams in the sense of Bryant (1986). No native theorem admission. */
    static final class Diagram {
        record Node(int rank,int low,int high) {}
        record Apply(Op op,int left,int right) {}
        final int[] rank;
        final List<Integer> order;
        final ArrayList<Node> nodes=new ArrayList<>();
        final Map<Node,Integer> intern=new HashMap<>();
        final Map<Apply,Integer> memo=new HashMap<>();
        final Map<Expr,Integer> compiled=new HashMap<>();
        final Counter work;
        Diagram(List<Integer> order,Counter work) {
            this.order=order;this.work=work;
            rank=new int[order.size()];
            for(int i=0;i<order.size();i++) rank[order.get(i)]=i;
            nodes.add(new Node(Integer.MAX_VALUE,0,0));nodes.add(new Node(Integer.MAX_VALUE,1,1));
        }
        int compile(Expr expr) {
            work.tick();
            Integer cached=compiled.get(expr);
            if(cached!=null) return cached;
            int id=switch(expr.op()) {
                case ZERO -> 0;
                case ONE -> 1;
                case VARIABLE -> node(rank[expr.index()],0,1);
                case NOT -> apply(Op.NOT,compile(expr.left()),0);
                case AND,OR -> apply(expr.op(),compile(expr.left()),compile(expr.right()));
            };
            compiled.put(expr,id);
            return id;
        }
        int node(int at,int low,int high) {
            if(low==high) return low;
            var node=new Node(at,low,high);
            var old=intern.get(node);
            if(old!=null) return old;
            int id=nodes.size();
            nodes.add(node);intern.put(node,id);
            return id;
        }
        int apply(Op op,int a,int b) {
            work.tick();
            if(a<2&&b<2) return switch(op) {case NOT -> 1-a;case AND -> a&b;case OR -> a|b;default -> throw new IllegalArgumentException();};
            var key=new Apply(op,a,b);
            var prior=memo.get(key);
            if(prior!=null) return prior;
            var l=nodes.get(a);var r=nodes.get(b);
            int top=Math.min(l.rank(),r.rank());
            int lo=apply(op,l.rank()==top?l.low():a,r.rank()==top?r.low():b);
            int hi=apply(op,l.rank()==top?l.high():a,r.rank()==top?r.high():b);
            int id=node(top,lo,hi);
            memo.put(key,id);
            return id;
        }
        long separate(int a,int b) {
            if(a==b) throw new IllegalArgumentException("Equivalent diagram roots");
            long bits=0;
            while(a>1||b>1) {
                work.tick();
                var l=nodes.get(a);var r=nodes.get(b);
                int top=Math.min(l.rank(),r.rank());
                int lo=l.rank()==top?l.low():a,ro=r.rank()==top?r.low():b;
                if(lo!=ro) {a=lo;b=ro;}
                else {
                    a=l.rank()==top?l.high():a;b=r.rank()==top?r.high():b;
                    bits|=1L<<order.get(top);
                }
            }
            return bits;
        }
    }

    private G2ExperimentTerms() {}
}
