package caveqol.client;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;

/**
 * Il client sposta subito l'oggetto cliccato e lo rimette a posto quando il
 * server annulla il clic: per un attimo l'icona segue il cursore. Nei menu del
 * server il clic parte lo stesso, ma il client non sposta niente da solo.
 * Se il server invece accetta lo spostamento, manda lui le caselle cambiate.
 */
public final class StillMenuIcons {
	private StillMenuIcons() {
	}

	public static boolean skipPrediction(AbstractContainerMenu menu, int slot, ContainerInput input) {
		if (!Config.get().stillMenuIcons || !(menu instanceof ChestMenu chest) || slot < 0) {
			return false;
		}
		// trascinare, o cliccare con qualcosa sul cursore: tutto normale
		if (input == ContainerInput.QUICK_CRAFT || !menu.getCarried().isEmpty()) {
			return false;
		}
		Screen screen = currentScreen();
		if (!(screen instanceof ContainerScreen || screen instanceof ChestScreen) || !CaveQol.onCaveServer()) {
			return false;
		}
		// casse, barili, ender chest: il titolo vanilla è una traduzione
		if (screen.getTitle().getContents() instanceof TranslatableContents) {
			return false;
		}
		String title = ChatFormatting.stripFormatting(screen.getTitle().getString());
		// i PV come casse normali: oggetti veri
		if (title.matches("Vault \\d")) {
			return false;
		}
		List<Integer> real = Config.get().realItemMenus.get(title);
		if (real == null) {
			return true;
		}
		return slot < chest.getRowCount() * 9 && !real.isEmpty() && !real.contains(slot);
	}

	private static Screen currentScreen() {
		return Minecraft.getInstance().gui.screen();
	}
}
