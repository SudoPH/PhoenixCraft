package com.phoenix.craft.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the reload / enable lifecycle decisions used by
 * {@code PhoenixCraft.syncCoreManagers} and {@code syncAdvancedManagers}
 * (roadmap 1.2.1 — reload lifecycle tests).
 */
class ManagerLifecycleTest {

    @Test
    void decideTruthTable() {
        assertEquals(ManagerLifecycle.Action.CREATE,
                ManagerLifecycle.decide(true, false));
        assertEquals(ManagerLifecycle.Action.KEEP,
                ManagerLifecycle.decide(true, true));
        assertEquals(ManagerLifecycle.Action.SHUTDOWN,
                ManagerLifecycle.decide(false, true));
        assertEquals(ManagerLifecycle.Action.NONE,
                ManagerLifecycle.decide(false, false));
    }

    @Test
    void simulatedBootReloadAndDisableSequence() {
        boolean exists = false;
        boolean flag = false;

        // Boot with the feature disabled — no manager created.
        assertEquals(ManagerLifecycle.Action.NONE, ManagerLifecycle.decide(flag, exists));

        // Enable via config + /pcraft reload — CREATE.
        flag = true;
        ManagerLifecycle.Action boot = ManagerLifecycle.decide(flag, exists);
        assertEquals(ManagerLifecycle.Action.CREATE, boot);
        if (boot == ManagerLifecycle.Action.CREATE) exists = true;

        // Reload without changes — KEEP (no duplicate instance, no shutdown).
        assertEquals(ManagerLifecycle.Action.KEEP, ManagerLifecycle.decide(flag, exists));

        // Disable via config + /pcraft reload — SHUTDOWN.
        flag = false;
        ManagerLifecycle.Action disable = ManagerLifecycle.decide(flag, exists);
        assertEquals(ManagerLifecycle.Action.SHUTDOWN, disable);
        if (disable == ManagerLifecycle.Action.SHUTDOWN) exists = false;

        // Another reload while still disabled — NONE, shutdown not repeated.
        assertEquals(ManagerLifecycle.Action.NONE, ManagerLifecycle.decide(flag, exists));

        // Plugin disable with the manager active — shutdown; boot again — create.
        flag = true;
        exists = true;
        assertEquals(ManagerLifecycle.Action.SHUTDOWN, ManagerLifecycle.decide(false, exists));
        assertEquals(ManagerLifecycle.Action.CREATE, ManagerLifecycle.decide(true, false));
    }

    @Test
    void dependencyGatedManagersOnlyEnableWhenDependencyExists() {
        // F12 recipe decay requires recipe-sharing.
        assertFalse(ManagerLifecycle.shouldEnable(true, false));
        assertTrue(ManagerLifecycle.shouldEnable(true, true));
        assertFalse(ManagerLifecycle.shouldEnable(false, true));
        assertFalse(ManagerLifecycle.shouldEnable(false, false));

        // F4/F5 outcome managers require RecipeAttributesManager.
        boolean outcomeFlag = true;
        boolean attributesAvailable = false;
        assertFalse(ManagerLifecycle.shouldEnable(outcomeFlag, attributesAvailable));
        attributesAvailable = true;
        assertTrue(ManagerLifecycle.shouldEnable(outcomeFlag, attributesAvailable));
        outcomeFlag = false;
        assertFalse(ManagerLifecycle.shouldEnable(outcomeFlag, attributesAvailable));
    }
}
