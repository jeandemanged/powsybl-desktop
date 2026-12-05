/**
 * Copyright (c) 2026, Artelys (https://www.artelys.com)
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 * SPDX-License-Identifier: MPL-2.0
 */
package com.powsybl.powsybldesktop.ui.logs;

import ch.qos.logback.classic.Level;
import com.powsybl.powsybldesktop.logs.LogsModel;
import com.powsybl.powsybldesktop.logs.LogsModel.LogEntry;
import com.powsybl.powsybldesktop.parameters.ApplicationParameters;
import com.powsybl.powsybldesktop.parameters.GuiParameters;
import com.powsybl.powsybldesktop.parameters.ParametersModel;
import com.powsybl.powsybldesktop.ui.testutil.AbstractHeadlessApplicationTest;
import com.powsybl.powsybldesktop.utils.Messages;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TableColumn;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.Clipboard;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link LogsModel} attaches a real, non-detachable Logback appender to the root logger on
 * construction. One instance is shared for this whole test class (via the static field, which
 * is initialized exactly once regardless of how many test methods run) to avoid accumulating
 * appenders on the root logger across test methods. It is created lazily in {@link #start}
 * rather than in a static initializer because its constructor starts a {@code Timeline}, which
 * needs the JavaFX toolkit, not yet running at class initialization when this class runs alone.
 *
 * @author Damien Jeandemange {@literal <damien.jeandemange at artelys.com>}
 */
class LogsViewControllerTest extends AbstractHeadlessApplicationTest {

    private static LogsModel logsModel;
    private static final Logger LOGGER = LoggerFactory.getLogger(LogsViewControllerTest.class);

    private LogsViewController controller;
    private ParametersModel parametersModel;
    private Stage stage;

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        FXMLLoader loader = new FXMLLoader(getClass().getResource(
                "/com/powsybl/powsybldesktop/ui/logs/logs-view.fxml"), Messages.bundle());
        Parent root = loader.load();
        controller = loader.getController();
        if (logsModel == null) {
            logsModel = new LogsModel();
        }
        parametersModel = new ParametersModel();
        controller.setModels(logsModel, parametersModel);

        stage.setScene(new Scene(root));
        stage.show();
    }

    @Test
    void emittingALogAddsARowVisibleThroughTheTable() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.warn("row test message");
        LogEntry event = waitForNextLogRow(sizeBefore);
        assertEquals("row test message", event.message());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void opensOnTheNewestLogs(boolean newestOnTop) throws Exception {
        VirtualFlow<?> flow = reopenWithTallRows(newestOnTop);
        assertTrue(showsNewest(flow, newestOnTop), () -> visibleRange(flow));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void followsNewLogsWhileShowingTheNewest(boolean newestOnTop) throws Exception {
        VirtualFlow<?> flow = reopenWithTallRows(newestOnTop);
        LOGGER.info("followed");
        waitForRow(flow, "followed");
        assertEquals("followed", newestVisible(flow, newestOnTop).message());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void staysOnTheRowsShownOnceScrolledAway(boolean newestOnTop) throws Exception {
        VirtualFlow<?> flow = reopenWithTallRows(newestOnTop);
        interact(() -> controller.tableView.scrollTo(150));
        // partly scrolled out, to keep as well
        interact(() -> flow.scrollPixels(10));
        waitForLayout(flow);
        Object onTop = flow.getFirstVisibleCell().getItem();
        double onTopY = flow.getFirstVisibleCell().getLayoutY();

        LOGGER.info("not followed");
        waitForRow(flow, "not followed");
        assertEquals(onTop, flow.getFirstVisibleCell().getItem());
        assertEquals(onTopY, flow.getFirstVisibleCell().getLayoutY(), 0.5);
    }

    // as opened from the toolbar on a session with many logs, some of them tall (stack traces)
    private VirtualFlow<?> reopenWithTallRows(boolean newestOnTop) throws Exception {
        List<LogEntry> entries = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            String message = i % 10 == 0 ? "error " + i + "\n\tat frame".repeat(40) : "info " + i;
            // numbered below this session's logs, as a study's
            entries.add(new LogEntry(i - 300L, i, i % 10 == 0 ? Level.ERROR : Level.INFO, message));
        }
        interact(() -> logsModel.restoreLogs(entries));
        VirtualFlow<?> flow = WaitForAsyncUtils.asyncFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(
                    "/com/powsybl/powsybldesktop/ui/logs/logs-view.fxml"), Messages.bundle());
            Parent root = loader.load();
            controller = loader.getController();
            parametersModel = new ParametersModel();
            parametersModel.getGuiParameters().setLogsNewestOnTop(newestOnTop);
            controller.setModels(logsModel, parametersModel);
            stage.setScene(new Scene(root));
            return (VirtualFlow<?>) controller.tableView.lookup(".virtual-flow");
        }).get();
        // the controller gives the table its rows, and scrolls to the newest, only once laid out in the scene
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !controller.tableView.getItems().isEmpty());
        waitForLayout(flow);
        return flow;
    }

    private void waitForRow(VirtualFlow<?> flow, String message) throws TimeoutException {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> isShown(message));
        waitForLayout(flow);
    }

    // the flow lays its cells out again on a pulse, which waiting for FX events alone doesn't wait for: until then
    // it may have no visible cell
    private void waitForLayout(VirtualFlow<?> flow) throws TimeoutException {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> WaitForAsyncUtils.asyncFx(
                () -> !controller.tableView.isNeedsLayout() && flow.getFirstVisibleCell() != null).get());
        WaitForAsyncUtils.waitForFxEvents();
    }

    private boolean showsNewest(VirtualFlow<?> flow, boolean newestOnTop) {
        return newestOnTop ? flow.getFirstVisibleCell().getIndex() == 0
                : flow.getLastVisibleCell().getIndex() == controller.tableView.getItems().size() - 1;
    }

    private static LogEntry newestVisible(VirtualFlow<?> flow, boolean newestOnTop) {
        return (LogEntry) (newestOnTop ? flow.getFirstVisibleCell() : flow.getLastVisibleCell()).getItem();
    }

    private String visibleRange(VirtualFlow<?> flow) {
        return "rows " + flow.getFirstVisibleCell().getIndex() + " to " + flow.getLastVisibleCell().getIndex()
                + " of " + controller.tableView.getItems().size();
    }

    @Test
    void loggedExceptionKeepsItsStackTrace() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        IllegalStateException exception = new IllegalStateException("broken");
        LOGGER.error(exception.toString(), exception);
        LogEntry event = waitForNextLogRow(sizeBefore);
        assertTrue(event.message().startsWith("java.lang.IllegalStateException: broken" + System.lineSeparator() + "\tat "), event.message());
        assertTrue(event.message().contains("loggedExceptionKeepsItsStackTrace"), event.message());

        sizeBefore = controller.tableView.getItems().size();
        LOGGER.error("context", exception);
        event = waitForNextLogRow(sizeBefore);
        assertTrue(event.message().startsWith("context" + System.lineSeparator() + "java.lang.IllegalStateException: broken"), event.message());
    }

    @Test
    void levelAndMessageCellValueFactoriesFormatCorrectly() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.error("boom");
        LogEntry event = waitForNextLogRow(sizeBefore);

        String level = controller.levelColumn.getCellValueFactory()
                .call(new TableColumn.CellDataFeatures<>(controller.tableView, controller.levelColumn, event))
                .getValue();
        String message = controller.messageColumn.getCellValueFactory()
                .call(new TableColumn.CellDataFeatures<>(controller.tableView, controller.messageColumn, event))
                .getValue();

        assertEquals("ERROR", level);
        assertEquals("boom", message);
    }

    @Test
    void newestLogIsOnTopByDefaultAndAtTheBottomWhenToggled() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.info("older");
        LOGGER.info("newer");
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS, () -> controller.tableView.getItems().size() >= sizeBefore + 2);

        assertEquals("newer", controller.tableView.getItems().getFirst().message());

        clickOn(controller.newestOnBottomToggleButton);
        assertEquals("newer", controller.tableView.getItems().getLast().message());
        assertEquals("older", controller.tableView.getItems().get(controller.tableView.getItems().size() - 2).message());

        // clicking the selected order keeps it selected
        clickOn(controller.newestOnBottomToggleButton);
        assertTrue(controller.newestOnBottomToggleButton.isSelected());

        clickOn(controller.newestOnTopToggleButton);
        assertEquals("newer", controller.tableView.getItems().getFirst().message());
    }

    @Test
    void levelTogglesShowSelectedLevelAndAbove() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.info("filtered info");
        LOGGER.warn("filtered warn");
        LOGGER.error("filtered error");
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS, () -> controller.tableView.getItems().size() >= sizeBefore + 3);
        assertTrue(isShown("filtered info") && isShown("filtered warn") && isShown("filtered error"));

        clickOn(controller.warnToggleButton);
        assertTrue(!isShown("filtered info") && isShown("filtered warn") && isShown("filtered error"));

        clickOn(controller.errorToggleButton);
        assertTrue(!isShown("filtered info") && !isShown("filtered warn") && isShown("filtered error"));
        assertTrue(controller.tableView.getItems().stream().allMatch(e -> e.level() == Level.ERROR));

        // clicking the selected level keeps it selected
        clickOn(controller.errorToggleButton);
        assertTrue(controller.errorToggleButton.isSelected());

        clickOn(controller.infoToggleButton);
        assertTrue(isShown("filtered info") && isShown("filtered warn") && isShown("filtered error"));
    }

    @Test
    void togglesEditAndFollowGuiParameters() {
        clickOn(controller.warnToggleButton);
        clickOn(controller.newestOnBottomToggleButton);
        assertEquals(GuiParameters.LogLevel.WARN, parametersModel.getGuiParameters().getLogsMinLevel());
        assertFalse(parametersModel.getGuiParameters().isLogsNewestOnTop());
        assertEquals(2, parametersModel.guiParametersRevisionProperty().get());

        // as after a parameters reset
        interact(() -> parametersModel.setParameters(ApplicationParameters.createDefault()));
        assertTrue(controller.infoToggleButton.isSelected());
        assertTrue(controller.newestOnTopToggleButton.isSelected());
    }

    private boolean isShown(String message) {
        return controller.tableView.getItems().stream().anyMatch(e -> message.equals(e.message()));
    }

    @Test
    void contextMenuCopiesMessageToClipboard() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.info("copied message");
        waitForNextLogRow(sizeBefore);
        WaitForAsyncUtils.waitForFxEvents();

        Node firstRow = lookup(".table-row-cell").nth(0).query();
        rightClickOn(firstRow);
        clickOn(Messages.get("desktop.common.action.copyMessage"));

        assertEquals("copied message", WaitForAsyncUtils.waitForAsyncFx(2000, () -> Clipboard.getSystemClipboard().getString()));
    }

    @Test
    void multiLineMessageGrowsRowAndOnlyTruncatedMessageHasTooltip() throws TimeoutException {
        int sizeBefore = controller.tableView.getItems().size();
        LOGGER.info("single line");
        LOGGER.info("line one\nline two\nline three");
        LOGGER.info("too long ".repeat(200));
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS, () -> controller.tableView.getItems().size() >= sizeBefore + 3);
        WaitForAsyncUtils.waitForFxEvents();

        LogsViewController.MessageCell singleLine = messageCell("single line");
        LogsViewController.MessageCell multiLine = messageCell("line one\nline two\nline three");
        LogsViewController.MessageCell tooLong = messageCell("too long ".repeat(200));

        // three lines: well over one line's row, which the theme pads (2em) while a multi-line cell has no vertical padding
        assertTrue(multiLine.getHeight() > 1.5 * singleLine.getHeight());
        assertEquals(singleLine.getHeight(), tooLong.getHeight());
        assertNull(singleLine.getTooltip());
        assertNull(multiLine.getTooltip());
        assertNotNull(tooLong.getTooltip());
        assertEquals("too long ".repeat(200), tooLong.getTooltip().getText());
    }

    private LogsViewController.MessageCell messageCell(String message) {
        return lookup(".table-cell").queryAll().stream()
                .filter(LogsViewController.MessageCell.class::isInstance)
                .map(LogsViewController.MessageCell.class::cast)
                .filter(cell -> message.equals(cell.getItem()))
                .findFirst()
                .orElseThrow();
    }

    // LogsModel flushes buffered log events onto the observable list once per second (see
    // LogsModel.flushTimeline) rather than immediately on append; the view shows newest first by default.
    private LogEntry waitForNextLogRow(int sizeBefore) throws TimeoutException {
        WaitForAsyncUtils.waitFor(2, TimeUnit.SECONDS, () -> controller.tableView.getItems().size() > sizeBefore);
        return controller.tableView.getItems().getFirst();
    }
}
