package com.melttape.api;

/**
 * Entrypoint interface implemented by external Melt Tape addons via {@code "melt_tape_addon"}.
 */
public interface MeltTapeAddon {
	String addonId();

	String displayName();

	void onRegister(MeltTapeAddonRegistrar registrar);
}
