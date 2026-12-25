package caveqol.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;

import net.minecraft.network.chat.Component;

/**
 * Righe del riquadro. Un materiale che serve sia dentro una ricetta aperta sia
 * più in alto va prima alla ricetta più interna: quello che manca si vede così
 * sulla riga più in alto.
 */
public final class PinSolver {
	/** path = chiavi dalla radice, separate da "/". */
	public record Row(String path, String key, int depth, long have, long need, boolean arrow, boolean open, Component lock) {
		public boolean done() {
			return have >= need;
		}
	}

	private record Node(String path, String key, int depth, long need) {
	}

	private PinSolver() {
	}

	public static List<Row> solve(PinData.Pin pin, Set<String> open, ToLongFunction<String> stock) {
		Map<String, Long> got = new HashMap<>();
		List<Node> nodes = new ArrayList<>();
		// quanto serve dentro dipende da quanto manca sopra: si ripete finché è stabile
		for (int i = 0; i < 20; i++) {
			nodes.clear();
			walk(pin, pin.root, 1, "", 0, open, got, nodes);
			Map<String, Long> left = new HashMap<>();
			Map<String, Long> now = new HashMap<>();
			List<Node> deepest = new ArrayList<>(nodes);
			deepest.sort(Comparator.comparingInt(Node::depth).reversed());
			for (Node n : deepest) {
				long free = left.computeIfAbsent(n.key(), stock::applyAsLong);
				long take = Math.min(n.need(), free);
				left.put(n.key(), free - take);
				now.put(n.path(), take);
			}
			boolean stable = now.equals(got);
			got = now;
			if (stable) {
				break;
			}
		}
		List<Row> rows = new ArrayList<>();
		for (Node n : nodes) {
			long have = got.getOrDefault(n.path(), 0L);
			boolean arrow = have < n.need() && craftable(pin, n.path(), n.key());
			boolean opened = arrow && open.contains(n.path());
			rows.add(new Row(n.path(), n.key(), n.depth(), have, n.need(), arrow, opened, opened ? pin.recipes.get(n.key()).lock() : null));
		}
		return rows;
	}

	private static void walk(PinData.Pin pin, List<PinData.Need> needs, long times, String parent, int depth, Set<String> open,
			Map<String, Long> got, List<Node> out) {
		for (PinData.Need need : needs) {
			String path = parent + need.key() + "/";
			long amount = need.amount() * times;
			out.add(new Node(path, need.key(), depth, amount));
			long missing = amount - got.getOrDefault(path, 0L);
			if (missing > 0 && open.contains(path) && craftable(pin, path, need.key())) {
				PinData.Recipe recipe = pin.recipes.get(need.key());
				walk(pin, recipe.needs(), Math.ceilDiv(missing, recipe.amount()), path, depth + 1, open, got, out);
			}
		}
	}

	/** Ha una ricetta e non sta già dentro se stesso. */
	private static boolean craftable(PinData.Pin pin, String path, String key) {
		String above = "/" + path.substring(0, path.length() - key.length() - 1);
		return pin.recipes.containsKey(key) && !above.contains("/" + key + "/");
	}
}
