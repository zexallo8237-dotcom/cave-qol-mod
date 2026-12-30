package caveqol.client.jei;

import caveqol.client.CaveQol;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * Le ricette del server in JEI (prima erano una mod a parte, SkriptJEI). Funzionano solo
 * se JEI è installato; se c'è ancora la mod vecchia lavora lei e questa parte sta ferma,
 * altrimenti gli oggetti sarebbero registrati due volte. Qui niente classi di JEI: si
 * carica anche senza.
 */
public final class JeiRecipes {
	/** Id delle ricette e delle categorie, uguali a prima: i segnalibri di JEI restano. */
	static final String NAMESPACE = "skriptjei";
	public static final String OLD_MOD = "skriptjei";
	private static final String JEI_MIN = "30.42.0";
	private static final boolean ACTIVE = !oldMod() && jeiReady();

	private JeiRecipes() {
	}

	public static boolean oldMod() {
		return FabricLoader.getInstance().isModLoaded(OLD_MOD);
	}

	public static boolean active() {
		return ACTIVE;
	}

	private static boolean jeiReady() {
		return FabricLoader.getInstance().getModContainer("jei").map(jei -> {
			try {
				return jei.getMetadata().getVersion().compareTo(Version.parse(JEI_MIN)) >= 0;
			} catch (VersionParsingException e) {
				return false;
			}
		}).orElse(false);
	}

	public static void register() {
		CaveQol.LOGGER.info("Ricette in JEI: {}", ACTIVE ? "attive" : oldMod() ? "le mostra la vecchia SkriptJEI" : "JEI non c'è");
		if (!ACTIVE) {
			return;
		}
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> RecipeSync.onJoin());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RecipeSync.onDisconnect());
		ClientTickEvents.END_CLIENT_TICK.register(RecipeSync::tick);
		ClientReceiveMessageEvents.ALLOW_GAME.register(RecipeSync::onGameMessage);
	}
}
