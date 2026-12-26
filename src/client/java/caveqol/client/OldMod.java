package caveqol.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import caveqol.client.jei.JeiRecipes;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * SkriptJEI è diventata parte di Cave QoL: a chi ha ancora la mod vecchia lo si ricorda
 * in chat a ogni ingresso, con un pulsante che la toglie alla chiusura del gioco. Il file
 * si toglie solo se il giocatore clicca.
 */
final class OldMod {
	private static boolean leaving;
	private static boolean told;
	private static int ticks;

	static void tick(Minecraft mc) {
		if (mc.player == null) {
			ticks = 0;
			told = false;
			return;
		}
		// dopo i messaggi dell'ingresso
		if (told || leaving || ++ticks < 160) {
			return;
		}
		told = true;
		if (!JeiRecipes.oldMod() || !CaveQol.onCaveServer()) {
			return;
		}
		Updater.say("§fSkriptJEI is now part of this mod: you don't need it anymore.");
		Component button = Component.literal("§a§l[REMOVE IT]").withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/caveqol removeold"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Deletes the SkriptJEI file from your\n§7mods folder when you close the game."))));
		Updater.chat(Component.literal("  ").append(button).append(Component.literal(" §7or delete it from your mods folder.")));
	}

	static void remove() {
		if (!JeiRecipes.oldMod()) {
			Updater.say("§7SkriptJEI is not installed: nothing to remove.");
			return;
		}
		if (!leaving) {
			Path old = Updater.jar(JeiRecipes.OLD_MOD);
			Path mine = Updater.jar(CaveQol.MOD_ID);
			if (old == null || mine == null) {
				Updater.say("§cI can't remove it from here: delete it from your mods folder.");
				return;
			}
			try {
				// da una copia: il nostro jar deve restare libero per gli aggiornamenti
				Path copy = FabricLoader.getInstance().getConfigDir().resolve("caveqol-remove.jar");
				Files.copy(mine, copy, StandardCopyOption.REPLACE_EXISTING);
				new ProcessBuilder(Updater.java(), "-Xmx32m", "-cp", copy.toAbsolutePath().toString(), ModSwap.class.getName(),
						Long.toString(ProcessHandle.current().pid()), old.toString())
						.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			} catch (IOException e) {
				CaveQol.LOGGER.error("SkriptJEI non tolta", e);
				Updater.say("§cSomething went wrong: delete it from your mods folder.");
				return;
			}
			leaving = true;
		}
		Updater.say("§aSkriptJEI will be removed when you close Minecraft.");
	}
}
