package genesis.learning;

import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;
import com.fasterxml.jackson.databind.JsonNode;

final class Objectives {
    record Target(int[] observed, float[] values, float[] preferred, int pairs) {}

    static Target target(Data.Row row) {
        int[] observed = row.observed().stream().mapToInt(Integer::intValue).toArray();
        int count = observed.length;
        var values = new float[count * 5];
        var preferred = new float[count * count];
        int pairs = 0;
        for (int i = 0; i < count; i++) {
            JsonNode outcome = row.outcomes().get(observed[i]);
            JsonNode primary = outcome.required("primary");
            JsonNode followup = outcome.required("downstream");
            values[i * 5] = primary.required("proofConstructed").asBoolean() ? 1 : 0;
            values[i * 5 + 1] = Data.verified(primary) ? 1 : 0;
            values[i * 5 + 2] = (float) Math.log1p(primary.required("steps").asInt() + followup.path("steps").asInt());
            values[i * 5 + 3] = outcome.required("reused").asInt();
            values[i * 5 + 4] = outcome.required("utility").floatValue();
        }
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < count; j++) {
                if (values[i * 5 + 4] - values[j * 5 + 4] > 1e-8f) {
                    preferred[i * count + j] = 1;
                    pairs++;
                }
            }
        }
        return new Target(observed, values, preferred, pairs);
    }

    static double reward(Data.Row row, int i) {
        var action = row.actions().get(i);
        var outcome = row.outcomes().get(i);
        var first = outcome.required("primary");
        var second = outcome.required("downstream");
        double admission = Data.verified(first) ? 1 + .12 * Math.min(action.required("concepts").asInt(), 3) : 0;
        int steps = first.required("steps").asInt() + second.path("steps").asInt();
        return admission + (Data.verified(second) ? .30 : 0) + .65 * outcome.required("reused").asInt()
            - .10 * steps / row.request().required("limits").required("proofWork").asInt();
    }

    static NDArray loss(NDManager scope, Policy.Forward output, Target target) {
        int count = target.observed().length;
        if (count == 0) throw new IllegalArgumentException("No measured supervision");
        NDArray observed = scope.create(target.values(), new Shape(count, 5));
        NDArray selected = Policy.rows(output.scores().expandDims(1), target.observed()).reshape(count);
        NDArray rank = target.pairs() == 0 ? selected.sum().mul(0)
            : Activation.softPlus(selected.expandDims(0).sub(selected.expandDims(1)))
                .mul(scope.create(target.preferred(), new Shape(count, count))).sum().div(target.pairs());
        NDArray aux = Policy.rows(output.auxiliary(), target.observed());
        NDArray event = bce(aux, observed, 0).add(bce(aux, observed, 1)).add(bce(aux, observed, 3)).div(3);
        NDArray effort = huber(aux.get(":, 2").sub(observed.get(":, 2")));
        NDArray utility = huber(aux.get(":, 4").sub(observed.get(":, 4")));
        NDArray value = huber(output.value().sub(observed.get(":, 4").mean()));
        return rank.add(event.mul(0.6f)).add(effort.mul(0.18f)).add(utility.mul(0.45f)).add(value.mul(0.25f));
    }

    private static NDArray bce(NDArray predicted, NDArray observed, int column) {
        var logit = predicted.get(":, " + column);
        return Activation.softPlus(logit).sub(logit.mul(observed.get(":, " + column))).mean();
    }

    private static NDArray huber(NDArray residual) {
        NDArray quadratic = residual.abs().minimum(1);
        return quadratic.square().mul(0.5f).add(residual.abs().sub(quadratic)).mean();
    }
}
