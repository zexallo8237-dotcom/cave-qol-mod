package caveqol.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Riquadro di anteprima accanto al menu: tasto destro su un'icona che ha
 * "preview" nel custom data (cosmetics.sk, pet_skins.sk): "kill <effetto> <drop>",
 * "trail <scia>" o "pet <oggetto> <aspetto>". Resta quella cliccata
 * finché non se ne clicca un'altra. Il disegno 3D passa da uno zombie finto: il gioco sa
 * mettere un'entità nell'interfaccia, e LivingEntityRendererMixin al posto suo
 * disegna la scena.
 */
public final class Preview {
	public static final RenderStateDataKey<Preview> KEY = RenderStateDataKey.create(() -> "caveqol preview");
	private static final int FULL = MobModels.FULL_LIGHT;
	/** Verso in cui cammina il giocatore, in gradi, e passo in blocchi al secondo. */
	private static final float YAW = 115;
	static final float PACE = 2.6f;

	/** Inquadratura scelta dall'utente (C): tre quarti davanti, un po' dall'alto. */
	private static final float FROM_ABOVE = 24;
	private static final float TURN = -30;

	private static Preview open;
	private static LivingEntity dummy;
	private static int x;
	private static int y;
	private static int w;
	private static int h;

	private final String what;
	private final String[] words;
	private final Component name;
	private long start = System.nanoTime();
	private MobKill kill;
	private ItemStack pet = ItemStack.EMPTY;
	/** Ingombro del modello, in blocchi. */
	private AABB petBox;

	private Preview(String what, Component name) {
		this.what = what;
		this.words = what.split(" ");
		this.name = name;
		if (words[0].equals("pet") && words.length > 2) {
			pet = PinData.model(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(words[1])), words[2]);
		}
	}

	private static String tag(ItemStack stack) {
		var data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? "" : data.copyTag().getStringOr("preview", "");
	}

	/** @return true se il clic apre l'anteprima: al server non arriva */
	public static boolean click(AbstractContainerMenu menu, int slot, int button, ContainerInput input) {
		if (button != 1 || input != ContainerInput.PICKUP || slot < 0 || slot >= menu.slots.size() || !menu.getCarried().isEmpty()) {
			return false;
		}
		ItemStack stack = menu.slots.get(slot).getItem();
		String what = tag(stack);
		if (what.isEmpty()) {
			return false;
		}
		Preview before = open;
		open = new Preview(what, title(stack));
		// un altro pet, piccone o scia: continua a girare o a camminare da dov'era.
		// Un effetto di uccisione invece ricomincia da capo
		if (before != null && before.words[0].equals(open.words[0]) && !open.words[0].equals("kill")) {
			open.start = before.start;
		}
		return true;
	}

	/** Nome senza il segno ✔ o ✖ davanti. */
	private static Component title(ItemStack stack) {
		String s = stack.getHoverName().getString().replaceFirst("^[✔✖] ", "");
		int color = 0xFFFFFF;
		for (Component c : stack.getHoverName().toFlatList()) {
			if (c.getStyle().getColor() != null && !c.getString().isBlank()) {
				color = c.getStyle().getColor().getValue();
			}
		}
		return Component.literal(s).withColor(color);
	}

	/** Posto occupato: JEI sposta i suoi oggetti. */
	static List<Rect2i> area() {
		return open == null || w == 0 ? List.of() : List.of(new Rect2i(x - 2, y, w + 4, h));
	}

	/** Fin dove possono arrivare le descrizioni: al bordo del riquadro, se il mouse è alla sua sinistra. */
	public static int edge(int width) {
		return open == null || w == 0 || Dock.mouseX() >= x ? width : x - 2;
	}

	/** Un gruppo di riquadri a destra, o sotto l'anteprima, sparisce finché è aperta. */
	static boolean hides(float left, float right, float middle) {
		return open != null && w > 0 && (left + right > middle * 2 || right > x);
	}

	/** @return true se il clic è sul riquadro: la X (o il tasto destro) lo chiude */
	public static boolean button(int button, boolean pressed) {
		if (open == null || w == 0 || Dock.mouseX() < x || Dock.mouseX() >= x + w || Dock.mouseY() < y || Dock.mouseY() >= y + h) {
			return false;
		}
		if (pressed && (button == 1 || Dock.mouseX() >= x + w - 14 && Dock.mouseY() < y + 14)) {
			open = null;
		}
		return true;
	}

	public static void draw(Screen screen, GuiGraphicsExtractor g) {
		if (open == null) {
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> s) || !(screen instanceof ItemLock.Hovered hovered)) {
			// anche con la schermata di JEI o delle impostazioni sopra
			w = 0;
			if (screen == null) {
				open = null;
			}
			return;
		}
		boolean any = false;
		for (Slot slot : s.getMenu().slots) {
			any |= !tag(slot.getItem()).isEmpty();
		}
		if (!any) {
			// un menu appena aperto riceve gli oggetti un attimo dopo
			w = 0;
			if (s.getMenu().slots.stream().limit(9).anyMatch(k -> k.hasItem())) {
				open = null;
			}
			return;
		}
		int[] box = hovered.caveqol$box();
		x = box[0] + box[2] + 4;
		y = box[1];
		h = box[3];
		w = Math.min(172, screen.width - x - 4);
		if (w < 60) {
			w = 0;
			return;
		}
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		Dock.frame(g, w, h, false, 0, 1);
		g.pose().popMatrix();
		Font font = Minecraft.getInstance().font;
		boolean onX = Dock.mouseX() >= x + w - 14 && Dock.mouseX() < x + w && Dock.mouseY() >= y && Dock.mouseY() < y + 14;
		g.text(font, "x", x + w - 10, y + 4, onX ? 0xFFFF7070 : 0xFFA0A0A8, false);
		int room = w - 20;
		int tw = font.width(open.name);
		float k = Math.min(1, room / (float) tw);
		g.pose().pushMatrix();
		g.pose().translate(x + 6, y + 5 + 4 * (1 - k));
		g.pose().scale(k, k);
		g.text(font, open.name, 0, 0, 0xFFFFFFFF, true);
		g.pose().popMatrix();
		g.fill(x + 1, y + 17, x + w - 1, y + 18, 0x40FFFFFF);
		open.scene(g);
	}

	private void scene(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (dummy == null || dummy.level() != mc.level) {
			dummy = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(mc.level, EntitySpawnReason.LOAD);
			if (dummy == null) {
				return;
			}
			// non è nel mondo: senza un numero il gioco si chiude quando la disegna
			dummy.setId(-823_700);
		}
		EntityRenderState state = mc.getEntityRenderDispatcher().extractEntity(dummy, 1);
		state.lightCoords = FULL;
		state.setData(KEY, this);
		int top = y + 19;
		int tall = h - 21;
		boolean trail = words[0].equals("trail");
		boolean isPet = words[0].equals("pet");
		// quanto è grande il riquadro rispetto a quello di partenza (112 x 149)
		float big = Math.min((w - 2) / 112f, tall / 149f);
		float scale = (isPet ? 62 : trail ? 46 : 33) * big;
		if (isPet) {
			ItemStackRenderState model = new ItemStackRenderState();
			mc.getItemModelResolver().updateForTopItem(model, pet, ItemDisplayContext.NONE, mc.level, null, 0);
			petBox = model.getModelBoundingBox();
			// più piccolo solo se girando non ci starebbe tutto
			double wide = Math.hypot(petBox.getXsize(), petBox.getZsize());
			double high = petBox.getYsize() * 0.92 + wide * 0.4;
			scale = (float) Math.min(scale, Math.min(tall * 0.92 / Math.max(0.1, high), (w - 2) * 0.94 / Math.max(0.1, wide)));
		}
		float feet = isPet ? 0 : (tall / 2f - (trail ? 32 : 28) * big) / scale;
		if (trail) {
			Font font = mc.font;
			String n = mc.player.getGameProfile().name();
			int nw = font.width(n);
			int cx = Math.min((int) (x + w / 2 + 21 * big), x + w - nw / 2 - 5);
			float ny = top + tall - 32 * big - 2.12f * scale - 10;
			g.fill(cx - nw / 2 - 2, (int) ny - 1, cx + nw / 2 + 2, (int) ny + 9, 0x50000000);
			g.text(font, n, cx - nw / 2, (int) ny, 0xFFFFFFFF, false);
		}
		Quaternionf turn = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-FROM_ABOVE));
		g.entity(state, scale, new Vector3f(trail ? 0.42f : 0, feet, 0), turn, null, x + 1, top, x + w - 1, top + tall);
	}

	private float seconds() {
		return (System.nanoTime() - start) / 1e9f;
	}

	/** Dal mixin: disegna la scena, in blocchi, con l'alto in su e chi guarda verso -Z. */
	public void submit(PoseStack stack, SubmitNodeCollector out) {
		stack.pushPose();
		stack.mulPose(Axis.YP.rotationDegrees(TURN));
		switch (words[0]) {
			case "kill" -> killScene(stack, out);
			case "trail" -> trailScene(stack, out);
			default -> {
				stack.mulPose(Axis.YP.rotationDegrees(seconds() * 40 + 200));
				// gira intorno al suo centro, che sta al centro del riquadro
				Vec3 c = petBox == null ? Vec3.ZERO : petBox.getCenter();
				stack.translate((float) -c.x, (float) -c.y + 0.04f * (float) Math.sin(seconds() * 1.6f), (float) -c.z);
				item(pet, stack, out);
			}
		}
		stack.popPose();
	}

	static void item(ItemStack item, PoseStack stack, SubmitNodeCollector out) {
		ItemStackRenderState state = new ItemStackRenderState();
		Minecraft mc = Minecraft.getInstance();
		mc.getItemModelResolver().updateForTopItem(state, item, ItemDisplayContext.NONE, mc.level, null, 0);
		state.submit(stack, out, FULL, OverlayTexture.NO_OVERLAY, 0);
	}

	static void bits(List<MobSpawn.Bit> bits, PoseStack stack, SubmitNodeCollector out) {
		out.submitCustomGeometry(stack, RenderTypes.entityCutout(MobSpawn.WHITE), (at, buffer) -> bits.forEach(b -> MobSpawn.cube(at, buffer, b, FULL)));
	}

	private void killScene(PoseStack stack, SubmitNodeCollector out) {
		if (kill == null || kill.over()) {
			kill = MobKill.preview(words[1], words.length > 2 ? words[2] : "copper_ingot");
		}
		stack.mulPose(Axis.YP.rotationDegrees(205));
		float s = kill == null ? 1 / 16f : kill.scale() / 16;
		stack.scale(s, s, s);
		List<MobSpawn.Bit> floor = new ArrayList<>();
		for (int i = -2; i < 2; i++) {
			for (int j = -2; j < 2; j++) {
				floor.add(new MobSpawn.Bit(i * 8 + 4, -2, j * 8 + 4, 8, 2, (i + j & 1) == 0 ? 0x4A4A52 : 0x3E3E46, false, 0, 0, 0));
			}
		}
		bits(floor, stack, out);
		if (kill != null) {
			kill.submit(stack, out);
		}
	}

	// ------------------------------------------------------------------- scie

	private void trailScene(PoseStack stack, SubmitNodeCollector out) {
		Minecraft mc = Minecraft.getInstance();
		float t = seconds();
		double a = Math.toRadians(YAW);
		float fx = -(float) Math.sin(a);
		float fz = (float) Math.cos(a);
		if (mc.getEntityRenderDispatcher().extractEntity(mc.player, 1) instanceof LivingEntityRenderState p) {
			p.lightCoords = FULL;
			p.bodyRot = YAW;
			p.yRot = 0;
			p.xRot = 0;
			p.walkAnimationPos = t * 9;
			p.walkAnimationSpeed = 0.55f;
			p.nameTag = null;
			p.shadowPieces.clear();
			p.outlineColor = 0;
			mc.getEntityRenderDispatcher().submit(p, new CameraRenderState(), 0, 0, 0, stack, out);
		}
		List<MobSpawn.Bit> bits = new ArrayList<>();
		// il terreno scorre sotto ai piedi
		float roll = t * PACE % 1;
		for (int k = -4; k <= 4; k++) {
			float d = (k - roll) * 8 + 4;
			if (Math.abs(d) < 26) {
				int color = (k + (int) (t * PACE) & 1) == 0 ? 0x4A4A52 : 0x3E3E46;
				for (int side = -1; side <= 0; side++) {
					float q = side * 8 + 4;
					bits.add(new MobSpawn.Bit(fx * d - fz * q, -2, fz * d + fx * q, 8, 2, color, false, 0, -YAW, 0));
				}
			}
		}
		String key = words.length > 1 ? words[1] : "";
		// gli stessi pezzi che si vedono nel mondo
		int rate = Trails.rate(key);
		int now = (int) (t * rate);
		for (int i = Math.max(0, now - (int) (Trails.life(key) * rate)); i <= now; i++) {
			float age = t - i / (float) rate;
			Trails.piece(bits, stack, out, key, i, age, -fx * age * PACE, 0, -fz * age * PACE, fx, fz, null);
		}
		stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
		bits(bits, stack, out);
	}
}
