package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Grounded011.chain;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.normalize;
import static genesis.ProofProgram09.succ;
import static genesis.ProofProgram09.zero;
import static genesis.Typed.*;

/** Explicit obligations for generated bridge terms, instantiations and induction motives. */
final class Plans017 {
    record Result(Certificate certificate, List<Holes017.Part> intermediate, List<Holes017.Proposal> proposals) {}

    static Result construct(Holes017.Goal goal, Factory013.Basis basis, List<String> history,
                            Function<int[],float[]> model, Holes017.Meter meter) {
        var open = Holes017.open(goal.proposition());
        if (!open.holes().isEmpty() || !(open.residual() instanceof Atom atom)) return new Result(null,List.of(),List.of());
        var typing = new Typed.Context(basis.declarations());
        int sort = typing.type(atom.equality().left(),open.locals());
        var proposals = new ArrayList<Holes017.Proposal>();
        var facts = new ArrayList<Holes017.Part>();
        var choices = Holes017.generateTerms(goal,open.locals(),sort,history,model,meter,6);
        for (var intermediate : choices) {
            if (intermediate.equals(atom.equality().left()) || intermediate.equals(atom.equality().right()) || !meter.attempt()) continue;
            Proposition first = atom(atom.equality().left(),intermediate);
            Proposition second = atom(intermediate,atom.equality().right());
            var a = verifyBranch(basis,open,first,meter,facts);
            var b = verifyBranch(basis,open,second,meter,facts);
            var useful = new ArrayList<Proposition>();
            if (a != null) useful.add(first);
            if (b != null) useful.add(second);
            proposals.add(new Holes017.Proposal(List.of(intermediate),useful,a != null && b != null));
            if (a != null && b != null) return new Result(wrap(open,chain(a,b)),facts,proposals);
            var theorem = instantiatePremise(open,atom,intermediate,basis,meter);
            if (theorem != null) return new Result(wrap(open,theorem),facts,proposals);
        }
        var inductive = induction(goal,basis,open,atom,choices,meter,proposals,facts);
        return new Result(inductive,facts,proposals);
    }

    private static Certificate verifyBranch(Factory013.Basis basis, Holes017.Open scope, Proposition wanted,
                                            Holes017.Meter meter, List<Holes017.Part> proved) {
        if (!meter.tick()) return null;
        if (meter.work >= meter.cap) return null;
        var closed = scope(scope,wanted);
        var r = Symbolic013.compare(basis,closed,Math.min(192,meter.cap-meter.work),
            Math.max(1,(meter.until-System.nanoTime())/1_000_000L),true);
        meter.work += r.work();
        var body = r.proof();
        if (body == null) return null;
        proved.add(new Holes017.Part(closed,body));
        for (int i = 0; i < scope.locals().size(); i++) {
            if (body.rule() != Rule.FORALL) return null;
            body=body.children().getFirst();
        }
        for (int i = 0; i < scope.hypotheses().size(); i++) {
            if (body.rule() != Rule.ASSUMPTION) return null;
            body=body.children().getFirst();
        }
        return body;
    }

    private static Certificate instantiatePremise(Holes017.Open open, Proposition target,Term argument,Factory013.Basis basis,
                                                   Holes017.Meter meter) {
        var typed = new Typed.Context(basis.declarations());
        for (int i = 0; i < open.hypotheses().size() && meter.tick(); i++) {
            var prop = open.hypotheses().get(i);
            if (!(prop instanceof All a) || typed.type(argument,open.locals()) != a.sort()) continue;
            if (instantiate(a.body(),open.locals().size(),argument).equals(target))
                return new Certificate(Rule.INSTANTIATE,0,0,0,List.of(argument),null,
                    List.of(Certificate.step(Rule.LOCAL,i,0,0)));
        }
        return null;
    }

    private static Certificate induction(Holes017.Goal goal,Factory013.Basis basis,Holes017.Open open,Atom atom,
                                         List<Term> choices,Holes017.Meter meter,List<Holes017.Proposal> attempts,
                                         List<Holes017.Part> proved) {
        if (!open.locals().equals(List.of(U)) || !open.hypotheses().isEmpty()) return null;
        var type = new Typed.Context(basis.declarations());
        var ordinary = atom.equality();
        for (var modelTerm : choices) {
            if (!meter.tick()) return null;
            if (!normalize(type,modelTerm,20).equals(normalize(type,ordinary.right(),20))) continue;
            var motive = new Equality(ordinary.left(),modelTerm);
            var initial = new Atom(substitute(motive,java.util.Map.of(0,zero())));
            var shifted = new Atom(substitute(motive,java.util.Map.of(0,succ(new Variable(0)))));
            var base = verifyBranch(basis,new Holes017.Open(List.of(),List.of(),List.of(),initial),initial,meter,proved);
            var step = verifyBranch(basis,new Holes017.Open(List.of(U),List.of(),List.of(new Atom(motive)),shifted),
                shifted,meter,proved);
            boolean full = base != null && step != null;
            attempts.add(new Holes017.Proposal(List.of(modelTerm),full ? List.of(initial,shifted) : List.of(),full));
            if (full) {
                var induction = new Certificate(Rule.INDUCT_U,0,0,0,List.of(motive.left(),motive.right()),null,List.of(base,step));
                var converted = new Certificate(Rule.CONVERT_EQUALITY,0,0,0,List.of(ordinary.left(),ordinary.right()),null,List.of(induction));
                return wrap(open,converted);
            }
        }
        return null;
    }

    private static Proposition scope(Holes017.Open open,Proposition wanted) {
        for (int i = open.hypotheses().size()-1; i >= 0; i--) wanted = new Implies(open.hypotheses().get(i),wanted);
        return Constructive.close(open.locals(),wanted);
    }

    private static Certificate wrap(Holes017.Open open, Certificate result) {
        for (int i = open.hypotheses().size()-1;i>=0;i--) result = Certificate.step(Rule.ASSUMPTION,i,0,0,result);
        for (int i = open.locals().size()-1;i>=0;i--) result = Certificate.step(Rule.FORALL,i,0,0,result);
        return result;
    }

    private Plans017() {}
}
