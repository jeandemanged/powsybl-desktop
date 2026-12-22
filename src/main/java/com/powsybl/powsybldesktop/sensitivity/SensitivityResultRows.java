/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.sensitivity;

import com.powsybl.contingency.ContingencyContext;
import com.powsybl.loadflow.LoadFlowResult;
import com.powsybl.sensitivity.SensitivityAnalysisResult;
import com.powsybl.sensitivity.SensitivityFactor;
import com.powsybl.sensitivity.SensitivityState;
import com.powsybl.sensitivity.SensitivityStateStatus;
import com.powsybl.sensitivity.SensitivityValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A sensitivity analysis result as shown, one state at a time: Open Load Flow doesn't report the values below the
 * sensitivity analysis parameters' thresholds, and gives NaN for a factor it couldn't compute (e.g. disconnected
 * equipment).
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class SensitivityResultRows {

    /**
     * A state's status, from its components' load flow statuses in the result (see {@link #status}).
     */
    public enum Status {
        SUCCESS,
        FAILURE,
        NO_IMPACT
    }

    /**
     * The pre-contingency state or a post-contingency one, and its status: only post-contingency states have one in
     * the result, a failed base case failing the whole analysis.
     */
    public record State(SensitivityState state, Status status) {
        public boolean preContingency() {
            return state.contingencyId() == null;
        }
    }

    /**
     * A factor of the shown state, the index of its matrix and its value: null when below the thresholds.
     */
    public record Row(int matrixIndex, SensitivityFactor factor, SensitivityValue value) {
    }

    private SensitivityResultRows() {
    }

    /**
     * The pre-contingency state then the post-contingency ones, in the result's order.
     */
    public static List<State> states(SensitivityAnalysisResult result) {
        Map<SensitivityState, Status> statuses = new HashMap<>();
        result.getStateStatuses().forEach(status -> statuses.put(status.getState(), status(status)));
        List<State> states = new ArrayList<>();
        states.add(new State(SensitivityState.PRE_CONTINGENCY, Status.SUCCESS));
        for (String contingencyId : result.getContingencyIds()) {
            SensitivityState state = SensitivityState.postContingency(contingencyId);
            states.add(new State(state, statuses.getOrDefault(state, Status.SUCCESS)));
        }
        return states;
    }

    /**
     * The status of a state from its components' load flow statuses (powsybl-core 7.5, Open Load Flow writing one, for
     * the main component): no impact when none was computed, failed when one wasn't, else a success. Results saved
     * before read back the same: SUCCESS as converged, FAILURE as failed and NO_IMPACT as not computed.
     */
    public static Status status(SensitivityStateStatus status) {
        List<LoadFlowResult.ComponentResult.Status> statuses = status.getComponentsLoadFlowStatusList().stream()
                .map(SensitivityStateStatus.ComponentStatus::status).toList();
        if (!statuses.isEmpty() && statuses.stream().allMatch(componentStatus -> componentStatus == LoadFlowResult.ComponentResult.Status.NO_CALCULATION)) {
            return Status.NO_IMPACT;
        }
        return statuses.stream().anyMatch(SensitivityResultRows::failed) ? Status.FAILURE : Status.SUCCESS;
    }

    private static boolean failed(LoadFlowResult.ComponentResult.Status status) {
        return switch (status) {
            case CONVERGED, NO_CALCULATION -> false;
            case MAX_ITERATION_REACHED, FAILED -> true;
        };
    }

    /**
     * The factors of {@code state}, as their contingency context says, in the order of {@code matrices}: the ones the
     * result was computed from, which it doesn't hold.
     */
    public static List<Row> rows(SensitivityAnalysisResult result, List<SensitivityFactorMatrix> matrices, SensitivityState state) {
        Map<Integer, SensitivityValue> values = new HashMap<>();
        result.getValues(state).forEach(value -> values.put(value.getFactorIndex(), value));
        List<SensitivityFactor> factors = result.getFactors();
        List<Row> rows = new ArrayList<>();
        int index = 0;
        for (int matrixIndex = 0; matrixIndex < matrices.size(); matrixIndex++) {
            int end = index + matrices.get(matrixIndex).factorCount();
            for (; index < end; index++) {
                SensitivityFactor factor = factors.get(index);
                if (appliesTo(factor.getContingencyContext(), state)) {
                    rows.add(new Row(matrixIndex, factor, values.get(index)));
                }
            }
        }
        return rows;
    }

    static boolean appliesTo(ContingencyContext context, SensitivityState state) {
        boolean preContingency = state.contingencyId() == null;
        return switch (context.getContextType()) {
            case ALL -> true;
            case NONE -> preContingency;
            case ONLY_CONTINGENCIES -> !preContingency;
            case SPECIFIC -> !preContingency && context.getContingencyId().equals(state.contingencyId());
        };
    }
}
