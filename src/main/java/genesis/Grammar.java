package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.Syntax.*;

final class Grammar {
    static List<Term> terms(List<Term> atoms, List<Definition> definitions, int maxSize, int limit) {
        var levels = new ArrayList<List<Term>>();
        var result = new ArrayList<Term>();
        levels.add(List.of());
        levels.add(atoms);
        result.addAll(atoms.subList(0, Math.min(atoms.size(), limit)));
        for (int size = 2; size <= maxSize && result.size() < limit; size++) {
            var level = new ArrayList<Term>();
            for (Term child : levels.get(size - 1)) {
                if (level.size() == limit - result.size()) break;
                level.add(new Succ(child));
            }
            calls:
            for (Definition definition : definitions) {
                for (int leftSize = 1; leftSize < size - 1; leftSize++) {
                    for (Term left : levels.get(leftSize)) {
                        for (Term right : levels.get(size - 1 - leftSize)) {
                            if (level.size() == limit - result.size()) break calls;
                            level.add(new Call(definition.id(), left, right));
                        }
                    }
                }
            }
            levels.add(level);
            result.addAll(level);
        }
        return result;
    }

    private Grammar() {}
}
