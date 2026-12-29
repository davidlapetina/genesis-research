package genesis.learning;

import ai.djl.Device;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class CurriculumModelTest {
    @TempDir Path temp;

    @Test
    void optimizerCheckpointRestoresAnIdenticalUpdateAndMask() throws Exception {
        try (var a = new CurriculumModel(true,57,Device.cpu());
             var b = new CurriculumModel(true,87,Device.cpu())) {
            assertEquals(16961, a.parameters());
            var graph = new CurriculumModel.Input(3,new float[3*48],new float[4*3*3],
                new int[] {0,1,2},new float[] {.1f,.2f,.3f,1,1,1,1,1, .2f,.3f,.4f,1,1,1,1,1, 99,0,0,0,0,0,0,0},
                new boolean[] {true,true,false},0,1,2);
            var pair = new CurriculumModel.Example(graph,new int[] {0},new int[] {1});
            assertNotEquals(2,a.choose(graph));
            a.learn(pair,true);
            Path checkpoint = temp.resolve("saved");
            a.save(checkpoint);
            b.load(checkpoint);
            assertEquals(a.choose(graph),b.choose(graph));
            a.learn(pair,true);
            b.learn(pair,true);
            Path x=temp.resolve("a"),y=temp.resolve("b");
            a.save(x);
            b.save(y);
            assertEquals(-1,Files.mismatch(x,y));
        }
    }
}
