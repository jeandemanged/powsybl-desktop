/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.network;

import com.powsybl.commons.PowsyblException;
import com.powsybl.iidm.network.regulation.RegulationMode;
import com.powsybl.iidm.network.regulation.VoltageRegulation;
import com.powsybl.iidm.network.regulation.VoltageRegulationHolder;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.util.StringConverter;

import java.util.Arrays;

/**
 * Table editing on top of the {@link VoltageRegulation} model (powsybl-core 7.4 and later), which replaced the per-equipment
 * regulation setters (setVoltageRegulatorOn, setTargetV, setRegulationMode...). An equipment may have no
 * {@link VoltageRegulation} yet: editing one of its attributes then creates a non-regulating one in the equipment's
 * default mode, as the deprecated setters did.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
public final class VoltageRegulations {

    public static final StringConverter<RegulationMode> MODE_FORMAT = new StringConverter<>() {
        @Override
        public String toString(RegulationMode value) {
            return value == null ? "" : modeLabel(value);
        }

        @Override
        public RegulationMode fromString(String text) {
            return Arrays.stream(RegulationMode.values())
                    .filter(mode -> toString(mode).equals(text))
                    .findFirst().orElseThrow();
        }
    };

    private VoltageRegulations() {
    }

    private static String modeLabel(RegulationMode mode) {
        return Messages.get(switch (mode) {
            case VOLTAGE -> "desktop.common.regulationMode.voltage";
            case REACTIVE_POWER -> "desktop.common.regulationMode.reactivePower";
            case VOLTAGE_PER_REACTIVE_POWER -> "desktop.common.regulationMode.voltagePerReactivePower";
            case REACTIVE_POWER_PER_ACTIVE_POWER -> "desktop.common.regulationMode.reactivePowerPerActivePower";
        });
    }

    public static RegulationMode mode(VoltageRegulationHolder<?> holder) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        return regulation == null ? null : regulation.getMode();
    }

    public static void setMode(VoltageRegulationHolder<?> holder, RegulationMode mode) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        if (regulation != null) {
            regulation.setMode(mode);
        } else {
            holder.newVoltageRegulation().withMode(mode).withRegulating(false).build();
        }
    }

    public static void setRegulating(VoltageRegulationHolder<?> holder, RegulationMode defaultMode, boolean regulating) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        if (regulation != null) {
            regulation.setRegulating(regulating);
        } else if (regulating) {
            holder.newVoltageRegulation().withMode(defaultMode).withRegulating(true).build();
        }
    }

    public static double targetValue(VoltageRegulationHolder<?> holder) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        return regulation == null ? Double.NaN : regulation.getTargetValue();
    }

    public static void setTargetValue(VoltageRegulationHolder<?> holder, RegulationMode defaultMode, double targetValue) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        if (regulation != null) {
            regulation.setTargetValue(targetValue);
        } else {
            holder.newVoltageRegulation().withMode(defaultMode).withRegulating(false).withTargetValue(targetValue).build();
        }
    }

    public static double targetDeadband(VoltageRegulationHolder<?> holder) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        return regulation == null ? Double.NaN : regulation.getTargetDeadband();
    }

    public static void setTargetDeadband(VoltageRegulationHolder<?> holder, RegulationMode defaultMode, double targetDeadband) {
        VoltageRegulation regulation = holder.getVoltageRegulation();
        if (regulation != null) {
            regulation.setTargetDeadband(targetDeadband);
        } else {
            holder.newVoltageRegulation().withMode(defaultMode).withRegulating(false).withTargetDeadband(targetDeadband).build();
        }
    }

    /**
     * Writes the value {@link VoltageRegulationHolder#getRegulatingTargetV()} reads: the remote target when
     * regulating a remote terminal in a voltage mode, the local target otherwise.
     */
    public static void setRegulatingTargetV(VoltageRegulationHolder<?> holder, double targetV) {
        if (holder.hasRegulatingTerminal()
                && (holder.isWithMode(RegulationMode.VOLTAGE) || holder.isWithMode(RegulationMode.VOLTAGE_PER_REACTIVE_POWER))) {
            holder.getVoltageRegulation().setTargetValue(targetV);
        } else {
            holder.setLocalTargetV(targetV);
        }
    }

    /**
     * The remote target when regulating a remote terminal's reactive power, the slope times the target P in the
     * reactive power per active power (tan φ) mode of a generator or a battery, the local target otherwise, each in its
     * own sign convention: load convention for the remote target, the holder's for the others. Unlike
     * {@link VoltageRegulationHolder#getRegulatingTargetQ()}, a remote target isn't converted to the holder's
     * convention.
     */
    public static double regulatingTargetQ(VoltageRegulationHolder<?> holder) {
        if (holder.isWithMode(RegulationMode.REACTIVE_POWER_PER_ACTIVE_POWER)) {
            return holder.getRegulatingTargetQ();
        }
        return remoteReactivePowerRegulation(holder) ? holder.getVoltageRegulation().getTargetValue() : holder.getLocalTargetQ();
    }

    /**
     * The holder's own target Q, in its sign convention: the slope times the target P in the tan φ mode, the local
     * target otherwise.
     */
    public static double ownTargetQ(VoltageRegulationHolder<?> holder) {
        return holder.isWithMode(RegulationMode.REACTIVE_POWER_PER_ACTIVE_POWER) ? holder.getRegulatingTargetQ() : holder.getLocalTargetQ();
    }

    /**
     * Writes the value {@link #regulatingTargetQ} reads, refused in the tan φ mode, whose target Q follows the slope.
     */
    public static void setRegulatingTargetQ(VoltageRegulationHolder<?> holder, double targetQ) {
        if (holder.isWithMode(RegulationMode.REACTIVE_POWER_PER_ACTIVE_POWER)) {
            throw new PowsyblException(Messages.get("voltageRegulation.targetQFollowsSlope"));
        }
        if (remoteReactivePowerRegulation(holder)) {
            holder.getVoltageRegulation().setTargetValue(targetQ);
        } else {
            holder.setLocalTargetQ(targetQ);
        }
    }

    private static boolean remoteReactivePowerRegulation(VoltageRegulationHolder<?> holder) {
        return holder.hasRegulatingTerminal() && holder.isWithMode(RegulationMode.REACTIVE_POWER);
    }
}
