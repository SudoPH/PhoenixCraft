package com.phoenix.craft.config;

/**
 * Pure lifecycle decisions used by {@link com.phoenix.craft.PhoenixCraft} when
 * synchronising managers with feature flags (on enable and on
 * {@code /pcraft reload}).
 *
 * @since 1.2.1
 */
public final class ManagerLifecycle {

    private ManagerLifecycle() {}

    /** What should happen to a manager given its feature flag and presence. */
    public enum Action {
        /** Flag is on and the manager does not exist yet. */
        CREATE,
        /** Flag is on and the manager already exists — reuse it. */
        KEEP,
        /** Flag is off and the manager exists — tear it down. */
        SHUTDOWN,
        /** Flag is off and no manager exists — nothing to do. */
        NONE
    }

    /**
     * Decide the lifecycle action for one manager.
     *
     * @param flagEnabled  whether the manager's feature flag is enabled
     * @param managerExists whether an instance is currently held
     */
    public static Action decide(boolean flagEnabled, boolean managerExists) {
        if (flagEnabled) return managerExists ? Action.KEEP : Action.CREATE;
        return managerExists ? Action.SHUTDOWN : Action.NONE;
    }

    /**
     * A manager that depends on another subsystem may only be active when its
     * own flag is on <em>and</em> the dependency is available.
     */
    public static boolean shouldEnable(boolean flagEnabled, boolean dependencyAvailable) {
        return flagEnabled && dependencyAvailable;
    }
}
