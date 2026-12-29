package genesis;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Constructive.*;
import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

final class ConstructiveTest {
    @TempDir Path path;

    @Test
    void scopedMultipleHypothesesAndWitnessesPassUnchangedLeanAudit() throws Exception {
        var scope=new Scope(List.of());
        var x=new Variable(0);
        var y=new Variable(1);
        var bridge=new Constructor(U,1,List.of(x));
        var lhs=new Atom(new Equality(x,bridge));
        var rhs=new Atom(new Equality(bridge,y));
        var proposition=close(List.of(U,U),new Implies(new Both(lhs,rhs),new Atom(new Equality(x,y))));
        var connective=new ConstructiveSearch(scope,160,()->false,List.of()).prove(proposition);
        assertNotNull(connective.certificate());
        var corpus=new Corpus(ObservationStudy.verifier());
        var verified=corpus.submit(new Concept.Proposal(90031,new Theorem(proposition,connective.certificate()),List.of()),
            path.resolve("conditional"),4000);
        assertEquals(LeanVerifier.Status.VERIFIED,verified.decision().status(),verified.decision().toString());
        assertTrue(verified.decision().axioms().isEmpty());

        var witness=new All(U,new Some(U,new Atom(new Equality(y,bridge))));
        var synthesis=new ConstructiveSearch(scope,160,()->false,List.of()).prove(witness);
        assertNotNull(synthesis.certificate());
        assertTrue(synthesis.witnesses().stream().anyMatch(a->a.branchClosed()&&a.term().equals(bridge)));
        var checked=corpus.submit(new Concept.Proposal(90032,new Theorem(witness,synthesis.certificate()),List.of()),
            path.resolve("witness"),4000);
        assertEquals(LeanVerifier.Status.VERIFIED,checked.decision().status(),checked.decision().toString());
        assertTrue(checked.decision().forbidden().isEmpty());
    }

    @Test
    void existentialEliminationPreservesTargetBinderAndRejectsAnEscapedVariable() throws Exception {
        var scope=new Scope(List.of());
        var x=new Variable(0);
        var y=new Variable(1);
        var premise=new Some(U,new Atom(new Equality(y,x)));
        var conclusion=new Some(U,new Atom(new Equality(new Constructor(U,1,List.of(y)),new Constructor(U,1,List.of(x)))));
        var rule=new All(U,new Implies(premise,conclusion));
        var result=new ConstructiveSearch(scope,160,()->false,List.of()).prove(rule);
        assertNotNull(result.certificate());
        var checked=new Corpus(ObservationStudy.verifier()).submit(
            new Concept.Proposal(90033,new Theorem(rule,result.certificate()),List.of()),path.resolve("scope"),4000);
        assertEquals(LeanVerifier.Status.VERIFIED,checked.decision().status(),checked.decision().toString());
        assertThrows(RuntimeException.class,()->new ConstructiveSearch(scope,40,()->false,List.of())
            .prove(new Atom(new Equality(x,x))));
    }
}
