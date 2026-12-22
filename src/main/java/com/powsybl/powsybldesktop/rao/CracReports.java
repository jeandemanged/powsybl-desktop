/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.rao;

import com.powsybl.commons.report.ReportNode;

import java.util.List;

/**
 * What happened to a CRAC, line by line, as reports of the Reports page.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class CracReports {

    private CracReports() {
    }

    /**
     * The report of the import or generation named {@code name}.
     */
    public static ReportNode creation(String name, List<String> lines) {
        ReportNode report = ReportNode.newRootReportNode()
                .withAllResourceBundlesFromClasspath()
                .withMessageTemplate("desktop.cracCreation")
                .withUntypedValue("name", name)
                .build();
        addLines(report, lines);
        return report;
    }

    /**
     * Why the flow CNECs which could not be added were not.
     */
    public static ReportNode skippedCnecs(List<String> lines) {
        ReportNode report = ReportNode.newRootReportNode()
                .withAllResourceBundlesFromClasspath()
                .withMessageTemplate("desktop.skippedFlowCnecs")
                .build();
        addLines(report, lines);
        return report;
    }

    private static void addLines(ReportNode report, List<String> lines) {
        lines.forEach(line -> report.newReportNode().withMessageTemplate("desktop.line").withUntypedValue("text", line).add());
    }
}
