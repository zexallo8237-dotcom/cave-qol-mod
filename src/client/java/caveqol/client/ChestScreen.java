package caveqol.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;

import caveqol.client.mixin.ContainerSizeAccessor;
import caveqol.client.mixin.SlotAccessor;

/**
 * Qualsiasi menu a cassa del server disegnato nello stile della mod, con le misure esatte della cassa vanilla
 * (Config.polishedMenus). È una cassa vera: clic, oggetti e JEI funzionano come sempre, cambia solo il disegno.
 * I pannelli del bordo diventano lo sfondo. L'inventario si vede dove serve (NO_INVENTORY) o sempre (Config.menuInventory).
 */
public final class ChestScreen extends AbstractContainerScreen<ChestMenu> {
	/** Misure vanilla: larghezza, bordo, titolo, casella. */
	private static final int W = 176;
	private static final int PAD = 7;
	private static final int TOP = 17;
	private static final int CELL = 18;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int EDGE = 0xFF4E4E58;
	private static final int GOLD = 0xFFFFC83C;
	/** Il nero del riempitivo del pack: dietro ai nodi degli alberi deve essere lo stesso. */
	private static final int FILLER = 0xFF18181C;

	/** Menu in cui si clicca solo in alto. Un menu nuovo che non è qui tiene l'inventario, quindi funziona comunque. */
	private static final Pattern NO_INVENTORY = Pattern.compile("Menu|Settings|Textures|Stats ➜ .*|.* ➜ Breakdown|Skill Levels|.* Skill|.*Collections?|Recipes?|Recipes[: ].*|Recipe Categories|Craftable Items"
			+ "|Rank Style.*|Titles|Pets|Pet ➜ .*|Mob Index|Mining Index|Lake Monsters|Drops ➜ .*|(Mining|Fishing) Perks|(Rod|Pickaxe) Ability|Heart of the (Cave|Tide)|Enchant Library.*"
			+ "|Guild|Guild (Tree|Quests|Members|Settings|Tag).*|Guide ➜ .*|Fast Travel|Cosmetics ➜ .*|Commissions|Call a Giant|Available Reforges|Accessory Resonance|Next Upgrades|Leaderboards|Drawing\\.\\.\\."
			+ "|Cave Weather|.*'s Lair.*|.* ➜ Invite|Harbor Repairs");
	/** Pezzi del pack larghi 18 che si toccano tra loro: alberi, livelli. */
	private static final Set<String> JOINED = Set.of("tree", "level");

	private final String name;
	private final boolean inventory;
	private final int rows;
	private final Map<Integer, Slot> places = new HashMap<>();

	private ChestScreen(ChestMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title);
		name = ChatFormatting.stripFormatting(title.getString());
		this.inventory = Config.get().menuInventory || !NO_INVENTORY.matcher(name).matches();
		rows = menu.getRowCount();
	}

	/** @return false se non è un menu del server, o se i menu restano quelli vanilla */
	public static boolean open(MenuType<?> type, int id, Component title) {
		if (!Config.get().polishedMenus || title.getContents() instanceof TranslatableContents || !CaveQol.onCaveServer()) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (!List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6).contains(type)) {
			return false;
		}
		ChestMenu menu = (ChestMenu) type.create(id, mc.player.getInventory());
		mc.player.containerMenu = menu;
		mc.gui.setScreen(new ChestScreen(menu, mc.player.getInventory(), title));
		return true;
	}

	// ------------------------------------------------------------- disposizione

	private static String model(ItemStack stack) {
		CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
		return data == null || data.strings().isEmpty() ? "" : data.strings().getFirst();
	}

	private static boolean filler(ItemStack stack) {
		String model = model(stack);
		return model.equals("menu_filler") || model.startsWith("menu_band");
	}

	private static boolean band(ItemStack stack) {
		return model(stack).startsWith("menu_band");
	}

	private boolean top(Slot slot) {
		return slot.index < rows * 9;
	}

	private static final Identifier CHEST = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");

	/** Altezza del menu senza inventario. */
	private int menuHeight() {
		return TOP + rows * CELL + PAD;
	}

	/** L'inventario è una finestra a parte (la texture vanilla scurita), o un pezzo unico col menu. */
	private static boolean apart() {
		return !Config.get().inventoryAttached;
	}

	/** Dove comincia l'inventario; attaccato è nello stesso posto della cassa vanilla. */
	private int low() {
		return apart() ? menuHeight() + 7 : TOP + rows * CELL;
	}

	private int fullHeight() {
		return inventory ? low() + 97 : menuHeight();
	}

	/** Mette la finestra e le caselle dell'inventario al loro posto. */
	private void arrange() {
		int h = fullHeight();
		ContainerSizeAccessor box = (ContainerSizeAccessor) (Object) this;
		box.caveqol$width(W);
		box.caveqol$height(h);
		leftPos = (width - W) / 2;
		topPos = (height - h) / 2;
		places.clear();
		for (Slot slot : menu.slots) {
			SlotAccessor at = (SlotAccessor) slot;
			int n = slot.index - rows * 9;
			if (n >= 0) {
				at.caveqol$x(inventory ? PAD + 1 + n % 9 * CELL : -9000 - n * 20);
				at.caveqol$y(inventory ? belowY(low(), n) : -9000);
			}
			places.put(slot.x << 16 | slot.y & 0xFFFF, slot);
		}
	}

	@Override
	protected void init() {
		super.init();
		arrange();
	}

	/** I pannelli del bordo non rispondono al mouse. */
	@Override
	protected boolean isHovering(int x, int y, int w, int h, double mx, double my) {
		Slot slot = w == 16 && h == 16 ? places.get(x << 16 | y & 0xFFFF) : null;
		if (slot == null) {
			return super.isHovering(x, y, w, h, mx, my);
		}
		return !(top(slot) && filler(slot.getItem())) && super.isHovering(x, y, w, h, mx, my);
	}

	// ------------------------------------------------------------------ disegno

	private void grow(GuiGraphicsExtractor g) {
		Anim.open(g, this, width / 2f, height / 2f);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// i pulsanti di ClientSort vicino al menu riordinerebbero le icone; quelli dell'inventario restano
		for (var child : List.copyOf(children())) {
			if (child.getClass().getName().contains("clientsort") && (!inventory || child.getRectangle().top() < topPos + TOP + rows * CELL)) {
				removeWidget(child);
			}
		}
		Look.fill(g, 0, 0, width, height, Anim.dim(this, 0x7D000000));
		g.pose().pushMatrix();
		grow(g);
		g.pose().translate(leftPos, topPos);
		Look.begin(1);
		int over = -1;
		for (Slot slot : menu.slots) {
			if (over(slot, mouseX, mouseY)) {
				over = slot.index;
			}
		}
		paint(g, name, rows, menu.slots.subList(0, rows * 9).stream().map(Slot::getItem).toList(), inventory, apart(), over);
		if (settings()) {
			boolean hot = overSettings(mouseX, mouseY);
			Look.box(g, PAD + 8 * CELL , TOP + (rows - 1) * CELL, CELL, CELL, hot ? 0xFF383C4A : 0xFF25252B, hot ? 0xFFA5A5AF : 0xFF3A3A44);
			g.item(MenuScreen.modIcon(), PAD + 8 * CELL + 1, TOP + (rows - 1) * CELL + 1);
			if (hot) {
				g.setTooltipForNextFrame(font, Component.literal("Mod Settings").withStyle(ChatFormatting.AQUA), mouseX, mouseY);
			}
		}
		g.pose().popMatrix();
	}

	/** La finestra senza oggetti, da (0, 0); over = casella sotto il mouse, contando anche l'inventario. */
	static void paint(GuiGraphicsExtractor g, String name, int rows, List<ItemStack> items, boolean inventory, boolean apart, int over) {
		int end = TOP + rows * CELL;
		Look.box(g, 0, 0, W, inventory && !apart ? end + 97 : end + PAD, 0xF01A1A1E, EDGE);
		Look.head(g, 0, 0, W, TOP - 1);
		Component title = Component.literal(name).withStyle(Look::title);
		if (Look.font().width(title) > W - 12) {
			title = Component.literal(Look.font().plainSubstrByWidth(name, W - 30) + "...").withStyle(Look::title);
		}
		g.centeredText(Look.font(), title, W / 2, 4, WHITE);
		boolean joined = items.stream().anyMatch(i -> JOINED.contains(model(i)));
		for (int r = 0; r < rows; r++) {
			int y = TOP + r * CELL;
			if (items.subList(r * 9, r * 9 + 9).stream().anyMatch(ChestScreen::band)) {
				Look.fill(g, PAD, y, PAD + 9 * CELL, y + CELL, 0xFF2E2E35);
			} else if (joined) {
				g.fill(PAD, y, PAD + 9 * CELL, y + CELL, FILLER);
			} else {
				Look.fill(g, PAD, y, PAD + 9 * CELL, y + CELL, 0xFF101014);
			}
		}
		for (int i = 0; i < rows * 9; i++) {
			ItemStack stack = items.get(i);
			if (!filler(stack) && !JOINED.contains(model(stack))) {
				Look.box(g, PAD + i % 9 * CELL, TOP + i / 9 * CELL, CELL, CELL, stack.isEmpty() ? 0xFF101014 : i == over ? 0xFF383C4A : 0xFF25252B, i == over ? 0xFFA5A5AF : 0xFF3A3A44);
			}
		}
		if (inventory) {
			inventory(g, apart ? end + PAD + 7 : end, apart, over - rows * 9);
		}
	}

	/** L'inventario vero del giocatore, con le stesse caselle e la stessa disposizione: cambia solo la texture. */
	private static void inventory(GuiGraphicsExtractor g, int y, boolean apart, int over) {
		if (apart) {
			int tint = Look.ore() ? 0xFF5E5E60 : Look.linear() ? 0xFF2E2F36 : 0xFF46464F;
			g.blit(RenderPipelines.GUI_TEXTURED, CHEST, 0, y - 4, 0, 0, W, 4, 256, 256, tint);
			g.blit(RenderPipelines.GUI_TEXTURED, CHEST, 0, y, 0, 126, W, 96, 256, 256, tint);
		}
		g.text(Look.font(), Component.translatable("container.inventory").withStyle(Look::title), PAD + 1, y + 3, 0xFFC8C8D0, false);
		for (int n = 0; n < 36; n++) {
			int a = PAD + n % 9 * CELL;
			int b = belowY(y, n) - 1;
			if (!apart) {
				Look.fill(g, a, b, a + 18, b + 18, 0xFF2E2E35);
				g.fill(a, b, a + 17, b + 1, 0xFF0A0A0C);
				g.fill(a, b, a + 1, b + 17, 0xFF0A0A0C);
				g.fill(a + 1, b + 17, a + 18, b + 18, 0xFF5C5C68);
				g.fill(a + 17, b + 1, a + 18, b + 18, 0xFF5C5C68);
			}
			if (n == over) {
				g.fill(a + 1, b + 1, a + 17, b + 17, 0x40FFFFFF);
			}
		}
	}

	/** Altezza dell'oggetto n dell'inventario che comincia a y: prima le tre righe, poi la hotbar. */
	private static int belowY(int y, int n) {
		return y + 14 + n / 9 * CELL + (n >= 27 ? 4 : 0);
	}

	/** Un menu d'esempio grande come quello vero, con gli oggetti del giocatore (LayoutScreen). */
	static void sample(GuiGraphicsExtractor g, String name, List<ItemStack> items, boolean vanilla, boolean inventory, boolean apart) {
		int rows = items.size() / 9;
		int end = TOP + rows * CELL;
		if (vanilla) {
			g.blit(RenderPipelines.GUI_TEXTURED, CHEST, 0, 0, 0, 0, W, end, 256, 256, WHITE);
			g.text(Minecraft.getInstance().font, name, 8, 6, 0xFF404040, false);
			if (inventory) {
				g.blit(RenderPipelines.GUI_TEXTURED, CHEST, 0, end, 0, 126, W, 96, 256, 256, WHITE);
				g.text(Minecraft.getInstance().font, Component.translatable("container.inventory"), 8, end + 3, 0xFF404040, false);
			} else {
				g.blit(RenderPipelines.GUI_TEXTURED, CHEST, 0, end, 0, 215, W, 7, 256, 256, WHITE);
			}
		} else {
			paint(g, name, rows, items, inventory, apart, -1);
		}
		for (int i = 0; i < items.size(); i++) {
			if (vanilla || !filler(items.get(i))) {
				g.item(items.get(i), PAD + 1 + i % 9 * CELL, TOP + 1 + i / 9 * CELL);
			}
		}
		if (!inventory) {
			return;
		}
		Inventory mine = Minecraft.getInstance().player.getInventory();
		for (int n = 0; n < 36; n++) {
			ItemStack stack = mine.getItem(n < 27 ? n + 9 : n - 27);
			int y = belowY(!vanilla && apart ? end + PAD + 7 : end, n);
			g.item(stack, PAD + 1 + n % 9 * CELL, y);
			g.itemDecorations(Minecraft.getInstance().font, stack, PAD + 1 + n % 9 * CELL, y);
		}
	}

	private boolean over(Slot slot, int mouseX, int mouseY) {
		return isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY) && !Dock.hovered();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.pose().pushMatrix();
		grow(g);
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.pose().popMatrix();
	}

	/** Il titolo è già nella fascia in alto. */
	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	@Override
	protected void extractSlot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY) {
		if (!top(slot)) {
			if (inventory) {
				super.extractSlot(g, slot, mouseX, mouseY);
			}
			return;
		}
		ItemStack stack = slot.getItem();
		if (filler(stack)) {
			return;
		}
		super.extractSlot(g, slot, mouseX, mouseY);
		if (todo(stack)) {
			MenuScreen.dot(g, slot.x + 11, slot.y);
		}
	}

	/** In /menu il server scrive in fondo alla descrizione che lì c'è qualcosa da fare (menuDot in menu.sk). */
	private boolean todo(ItemStack stack) {
		ItemLore lore = name.equals("Menu") ? stack.get(DataComponents.LORE) : null;
		return lore != null && !lore.lines().isEmpty() && lore.lines().getLast().getString().startsWith("●");
	}

	// -------------------------------------------------- impostazioni della mod

	/** In /menu l'ultima casella in basso a destra apre le impostazioni della mod. */
	private boolean settings() {
		return name.equals("Menu");
	}

	private boolean overSettings(double mx, double my) {
		double x = mx - leftPos - PAD - 8 * CELL;
		double y = my - topPos - TOP - (rows - 1) * CELL;
		return settings() && x >= 0 && y >= 0 && x < CELL && y < CELL;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0 && overSettings(event.x(), event.y())) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
			TreeData.show(new SettingsScreen(null));
			return true;
		}
		return super.mouseClicked(event, doubled);
	}
}
