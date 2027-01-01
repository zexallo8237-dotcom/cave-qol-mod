package caveqol.client;

import java.util.List;
import java.util.function.BiFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

/**
 * Da un menu del server all'altro senza sfarfallio. Il server manda prima il menu vuoto e poi i suoi oggetti, e a volte chiude quello di prima
 * un attimo prima di aprire il nuovo: se un fotogramma cade in mezzo si vede una cassa vuota, o niente. Qui il menu di prima resta sullo schermo
 * finché quello nuovo non è pieno.
 */
public final class MenuSwap {
	private static final List<MenuType<?>> CHESTS = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4,
			MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);
	/** Quanto si aspetta al massimo, in nanosecondi: gli oggetti del menu nuovo, e il menu nuovo dopo una chiusura (il server fa passare un tick). */
	private static final long FILL = 150_000_000L;
	private static final long CLOSE = 110_000_000L;

	/** Il menu nuovo che aspetta i suoi oggetti. */
	private static AbstractContainerScreen<?> next;
	private static long nextSince;
	/** Il menu che il server ha chiuso e che si vede ancora. */
	private static Screen held;
	private static int heldId;
	private static long heldSince;
	/** L'ultimo clic era sul pulsante Close: si chiude subito. */
	private static boolean closing;

	private MenuSwap() {
	}

	static boolean chest(MenuType<?> type) {
		return CHESTS.contains(type);
	}

	/** Un menu del server con l'aspetto vanilla. @return false se non lo è: lo apre il gioco */
	public static boolean open(MenuType<?> type, int id, Component title) {
		if (title.getContents() instanceof TranslatableContents || !chest(type) || !CaveQol.onCaveServer()) {
			return false;
		}
		start(type, id, (menu, inventory) -> new ContainerScreen(menu, inventory, title));
		return true;
	}

	static void start(MenuType<?> type, int id, BiFunction<ChestMenu, Inventory, AbstractContainerScreen<?>> screen) {
		Minecraft mc = Minecraft.getInstance();
		ChestMenu menu = (ChestMenu) type.create(id, mc.player.getInventory());
		mc.player.containerMenu = menu;
		held = null;
		closing = false;
		next = screen.apply(menu, mc.player.getInventory());
		nextSince = System.nanoTime();
	}

	/** Sono arrivati gli oggetti di un menu. */
	public static void filled(int id) {
		if (next != null && next.getMenu().containerId == id) {
			show();
		}
	}

	private static void show() {
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerScreen<?> screen = next;
		next = null;
		// chiuso nel frattempo con Esc, o al suo posto c'è già un altro menu
		if (mc.player == null || mc.player.containerMenu != screen.getMenu()) {
			return;
		}
		Anim.swap(mc.gui.screen(), screen);
		mc.gui.setScreen(screen);
	}

	/** Un clic in un menu, prima che parta. */
	public static void clicked(AbstractContainerMenu menu, int slot) {
		var data = slot < 0 || slot >= menu.slots.size() ? null : menu.slots.get(slot).getItem().get(DataComponents.CUSTOM_MODEL_DATA);
		closing = data != null && data.strings().contains("menu_close");
	}

	/** Il server chiude il menu. @return true se per un attimo resta sullo schermo, nel caso ne apra subito un altro */
	public static boolean hold(int id) {
		Minecraft mc = Minecraft.getInstance();
		if (closing || mc.player == null || mc.player.containerMenu.containerId != id || id == 0 || !CaveQol.onCaveServer()
				|| !(mc.gui.screen() instanceof AbstractContainerScreen<?> open) || open.getMenu() != mc.player.containerMenu) {
			closing = false;
			return false;
		}
		held = open;
		heldId = id;
		heldSince = System.nanoTime();
		return true;
	}

	/** A ogni fotogramma e a ogni tick: se il resto non arriva, si va avanti lo stesso. */
	public static void tick() {
		long now = System.nanoTime();
		if (next != null && now - nextSince > FILL) {
			show();
		}
		if (held != null && now - heldSince > CLOSE) {
			Minecraft mc = Minecraft.getInstance();
			Screen was = held;
			held = null;
			if (mc.player != null && mc.player.containerMenu.containerId == heldId) {
				if (mc.gui.screen() == was) {
					mc.player.clientSideCloseContainer();
				} else {
					mc.player.containerMenu = mc.player.inventoryMenu;
				}
			}
		}
	}
}
