/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.rao;

import com.powsybl.openrao.data.raoresult.api.ComputationStatus;
import com.powsybl.openrao.data.raoresult.api.RaoResult;
import com.powsybl.openrao.data.raoresult.api.extension.CostResult;
import com.powsybl.openrao.data.raoresult.api.extension.FlowResult;
import com.powsybl.openrao.data.raoresult.api.extension.Metadata;

import java.util.Optional;

/**
 * Reads a {@link RaoResult} through its extensions (OpenRAO 7.6): the result itself only holds the remedial actions
 * activated per state, its status, flows and costs being optional extensions, absent when the RAO couldn't compute them
 * (a failed or interrupted run). {@code RaoResult}'s own getters for them are deprecated and throw on a missing one.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class RaoResults {

    private RaoResults() {
    }

    /**
     * The overall computation status, {@link ComputationStatus#DEFAULT} when the result has none.
     */
    public static ComputationStatus status(RaoResult result) {
        Metadata metadata = result.getExtension(Metadata.class);
        return metadata == null ? ComputationStatus.DEFAULT : metadata.getComputationStatus();
    }

    /**
     * The execution details (the optimization steps run, or why it failed), if any.
     */
    public static Optional<String> executionDetails(RaoResult result) {
        Metadata metadata = result.getExtension(Metadata.class);
        return metadata == null ? Optional.empty() : metadata.getExecutionDetails();
    }

    public static Optional<FlowResult> flows(RaoResult result) {
        FlowResult flows = result.getExtension(FlowResult.class);
        return Optional.ofNullable(flows);
    }

    public static Optional<CostResult> costs(RaoResult result) {
        CostResult costs = result.getExtension(CostResult.class);
        return Optional.ofNullable(costs);
    }
}
