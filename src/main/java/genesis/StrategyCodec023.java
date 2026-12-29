package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import static genesis.StrategyLanguage023.*;
import static genesis.StrategyProblems023.Problem;

final class StrategyCodec023 {
    record Example(int[] sequence,int proofStart,String program,String definition) {}
    static final int OPCODE=8, ARGUMENT=30, END=63;

    static List<Integer> prompt(Problem problem) {
        var g=problem.goal();
        return new ArrayList<>(List.of(1,40+StrategyProblems023.spec(problem.world()).focus().ordinal(),
            44+Math.min(g.binders().size(),5),50+Math.min(5,g.conclusion().size()/6),
            56+Math.min(5,g.premises().size())));
    }

    static Example example(Problem p,Node node) {
        var prefix=prompt(p);
        int start=prefix.size();
        encode(node,prefix);
        prefix.add(END);
        return new Example(tokens(prefix),start,node.id(),p.world().id());
    }

    private static void encode(Node n,List<Integer> output) {
        output.add(OPCODE+n.code().ordinal());
        if(n.code().parameters>1) output.add(ARGUMENT+n.argument());
        for(var child:n.children()) encode(child,output);
    }

    static Node propose(Problem p,Random random,Function<int[],float[]> model,int[] calls) {
        return decode(prompt(p),random,model,calls,0);
    }

    private static Node decode(List<Integer> state,Random random,Function<int[],float[]> model,int[] calls,int depth) {
        var codes=new ArrayList<Code>();
        for(var code:Code.values()) if(code!=Code.CALL&&(depth<4||code.arity==0)) codes.add(code);
        var selected=codes.get(sample(codes.stream().mapToInt(c->OPCODE+c.ordinal()).toArray(),state,random,model,calls));
        state.add(OPCODE+selected.ordinal());
        int arg=0;
        if(selected.parameters>1) {
            arg=sample(new int[]{ARGUMENT,ARGUMENT+1,ARGUMENT+2,ARGUMENT+3},state,random,model,calls);
            state.add(ARGUMENT+arg);
        }
        var children=new ArrayList<Node>();
        for(int i=0;i<selected.arity;i++) children.add(decode(state,random,model,calls,depth+1));
        return new Node(selected,arg,null,children);
    }

    private static int sample(int[] legal,List<Integer> state,Random random,Function<int[],float[]> model,int[] calls) {
        if(model==null) return random.nextInt(legal.length);
        calls[0]++;
        var scores=model.apply(tokens(state));
        int best=0;
        double top=Double.NEGATIVE_INFINITY;
        for(int i=0;i<legal.length;i++) {
            double score=scores[legal[i]]-.85*Math.log(-Math.log(1-random.nextDouble()));
            if(score>top) { top=score;best=i; }
        }
        return best;
    }

    private static int[] tokens(List<Integer> tokens) { return tokens.stream().mapToInt(Integer::intValue).toArray(); }
}
