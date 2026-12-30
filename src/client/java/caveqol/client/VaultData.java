package caveqol.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.InflaterInputStream;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * I PV sul canale caveqol:vault (plugin CaveVaults del server, tools/vaults). Il server manda gli
 * oggetti e poi solo quelli che cambiano; la mod manda solo quale oggetto è stato cliccato e come:
 * quanti sono e dove vanno lo decide il server.
 */
public final class VaultData {
	static final int STACK = 1, ONE = 2, HALF = 3, MOVE = 4, MOVE_ALL = 5, PUT_ALL = 6, PUT_ONE = 7, DEPOSIT = 8, DEPOSIT_ALL = 9, SACK = 10, SACK_MOVE = 11, SACK_FIRST = 12, FILL_SACKS = 13, VIEW = 14, FILL = 15, CRAFT = 16, GRID_OUT = 17, GRID_CLEAR = 18;
	static final int SLOTS = 5;

	/** Un messaggio del canale, così com'è. */
	public record Message(byte[] data) implements CustomPacketPayload {
		static final Type<Message> TYPE = new Type<>(Identifier.fromNamespaceAndPath(CaveQol.MOD_ID, "vault"));
		static final StreamCodec<FriendlyByteBuf, Message> CODEC = StreamCodec.of((buf, m) -> buf.writeBytes(m.data), buf -> {
			byte[] data = new byte[buf.readableBytes()];
			buf.readBytes(data);
			return new Message(data);
		});

		@Override
		public Type<Message> type() {
			return TYPE;
		}
	}

	static final class Entry {
		int id;
		String key = "";
		ItemStack item = ItemStack.EMPTY;
		int count;
		/** Quanti stanno nelle sack degli slot. */
		int sack;
		String name = "";

		int perSlot() {
			return Math.max(1, item.getMaxStackSize());
		}

		int slots() {
			return (count - sack + perSlot() - 1) / perSlot();
		}
	}

	static final Map<Integer, Entry> ENTRIES = new HashMap<>();
	static final ItemStack[] SACKS = new ItemStack[SLOTS];
	static int number;
	static int size;
	static int used;
	static int sackSlots;
	static int mining;
	/** Vault sbloccati, da 1 a 5. */
	static int unlocked = 1;
	/** Quello che si mette va prima nelle sack degli slot. */
	static boolean sackFirst = true;

	/** Uno spostamento dai PV alle sack. */
	record Moved(ItemStack item, int count) {
	}

	/** Resoconto dell'ultimo "Move to Sacks" e quando è arrivato. */
	static java.util.List<Moved> moved = java.util.List.of();
	static long movedAt;
	/** Il server ha la griglia di crafting; quello che si ottiene adesso e il requisito che manca ("" = nessuno). */
	static boolean crafting;
	/** Chiave -> quanti in tutti i PV e nelle sack. */
	static final Map<String, Integer> STOCK = new HashMap<>();
	static ItemStack result = ItemStack.EMPTY;
	static String resultLock = "";
	/** Cambia a ogni messaggio. */
	static int version;
	static boolean ready;

	private VaultData() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(Message.TYPE, Message.CODEC, 4 << 20);
		PayloadTypeRegistry.serverboundPlay().register(Message.TYPE, Message.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Message.TYPE, (message, context) -> {
			try {
				read(message.data);
			} catch (Exception e) {
				CaveQol.LOGGER.warn("Vaults: {}", e.toString());
			}
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			ready = false;
			ENTRIES.clear();
			if (!Config.get().fullVaults) {
				settings();
			}
		});
	}

	/** Schermata della mod o casse normali. */
	static void settings() {
		send(0, Config.get().fullVaults ? 1 : 0);
	}

	static void send(int action, int value) {
		if (ClientPlayNetworking.canSend(Message.TYPE)) {
			ClientPlayNetworking.send(new Message(ByteBuffer.allocate(5).put((byte) action).putInt(value).array()));
		}
	}

	/** Il + di JEI: riempie la griglia con quello che il giocatore ha. */
	public static void fill(String recipe, boolean max) {
		if (ClientPlayNetworking.canSend(Message.TYPE)) {
			byte[] id = recipe.getBytes(StandardCharsets.UTF_8);
			ClientPlayNetworking.send(new Message(ByteBuffer.allocate(7 + id.length).put((byte) FILL).putInt(max ? 1 : 0).putShort((short) id.length).put(id).array()));
			Config.get().vaultCraft = true;
			Config.save();
		}
	}

	/** I PV sono aperti (anche con JEI davanti) e il server ha la griglia di crafting. */
	public static boolean canCraft() {
		return crafting && VaultScreen.isOpen();
	}

	/** Quanti oggetti con questa chiave si possono mettere nella griglia: PV, sack, inventario e quelli già lì. */
	static int have(String key) {
		int n = STOCK.getOrDefault(key, 0);
		var player = net.minecraft.client.Minecraft.getInstance().player;
		for (var slot : player.containerMenu.slots) {
			if (slot.hasItem() && key.equals(caveqol.client.jei.SkriptJeiPlugin.customItemId(slot.getItem()))) {
				n += slot.getItem().getCount();
			}
		}
		return n;
	}

	private static void read(byte[] bytes) throws Exception {
		boolean full = bytes[0] == 1;
		try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(bytes, 1, bytes.length - 1)))) {
			if (full) {
				ENTRIES.clear();
				number = in.readInt();
				size = in.readInt();
				java.util.Arrays.fill(SACKS, ItemStack.EMPTY);
				sackSlots = 0;
			}
			used = in.readInt();
			for (int n = in.readInt(); n > 0; n--) {
				int id = in.readInt();
				Entry entry = ENTRIES.computeIfAbsent(id, i -> new Entry());
				entry.id = id;
				entry.count = in.readInt();
				entry.sack = in.readInt();
				if (in.readBoolean()) {
					entry.key = in.readUTF();
					entry.item = item(in);
					entry.name = entry.item.getHoverName().getString().toLowerCase();
				}
				if (entry.count <= 0) {
					ENTRIES.remove(id);
				}
			}
			if (in.readBoolean()) {
				sackSlots = in.readInt();
				for (int i = 0; i < SLOTS; i++) {
					SACKS[i] = item(in);
				}
			}
			sackFirst = in.readBoolean();
			if (in.readBoolean()) {
				java.util.List<Moved> all = new java.util.ArrayList<>();
				for (int n = in.readInt(); n > 0; n--) {
					all.add(new Moved(item(in), in.readInt()));
				}
				moved = all;
				movedAt = System.currentTimeMillis();
			}
			mining = in.readInt();
			unlocked = in.readInt();
			if (full) {
				crafting = false;
				result = ItemStack.EMPTY;
				resultLock = "";
			}
			// un server di prima si ferma qui
			int more = in.read();
			crafting |= more >= 0;
			if (more == 1) {
				result = item(in);
				resultLock = in.readUTF();
			}
			if (more >= 0 && in.readBoolean()) {
				STOCK.clear();
				for (int n = in.readInt(); n > 0; n--) {
					STOCK.put(in.readUTF(), in.readInt());
				}
			}
		}
		ready = true;
		version++;
	}

	private static ItemStack item(DataInputStream in) throws Exception {
		byte[] snbt = in.readNBytes(in.readInt());
		return snbt.length == 0 ? ItemStack.EMPTY : PinData.parseItem(new String(snbt, StandardCharsets.UTF_8));
	}
}
