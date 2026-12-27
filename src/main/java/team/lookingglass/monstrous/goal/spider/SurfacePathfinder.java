package team.lookingglass.monstrous.goal.spider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SurfacePathfinder {
    private static final int MAX_EXPANSIONS = 400;
    private static final int RANGE = 20;
    private static final int WANDER_EXPANSIONS = 300;
    private static final int WANDER_RANGE = 12;
    private static final double FLOOR_COST = 1.0D;
    private static final double WANDER_FLOOR_COST = 2.5D;
    private static final double SURFACE_COST = 0.8D;
    private static final double CORNER_LIFT = 0.1D;

    public enum Kind { NORMAL, CORNER, RAMP }

    public record Step(BlockPos cell, Vec3 rest, Direction face, Kind kind) {
        public Step(BlockPos cell, Vec3 rest, Direction face) {
            this(cell, rest, face, Kind.NORMAL);
        }
    }

    private static final class Node {
        final BlockPos pos;
        final Step step;
        Node parent;
        double g;
        double f;

        Node(BlockPos pos, Step step) {
            this.pos = pos;
            this.step = step;
        }
    }

    private SurfacePathfinder() {}

    public static @Nullable List<Step> find(Level level, Spider spider, Vec3 goal) {
        return search(level, spider, goal, null);
    }

    public static @Nullable List<Step> findCell(Level level, Spider spider, BlockPos cell) {
        return search(level, spider, Vec3.atBottomCenterOf(cell), cell);
    }

    public static @Nullable Step stepAt(Level level, Spider spider, BlockPos cell) {
        return computeStep(level, spider, cell);
    }

    public static @Nullable List<Step> wander(Level level, Spider spider, RandomSource random, boolean preferSurface) {
        BlockPos start = startCell(spider);
        if (unloaded(level, start)) return null;

        Search s = new Search(level, spider, start, WANDER_RANGE, null);
        List<Node> reached = new ArrayList<>();
        List<Node> onSurface = new ArrayList<>();
        int expansions = 0;
        Node cur;
        while (expansions < WANDER_EXPANSIONS && (cur = s.poll()) != null) {
            expansions++;
            if (cur.g >= 3.0D) {
                reached.add(cur);
                if (cur.step.face() != Direction.DOWN) onSurface.add(cur);
            }
            s.expand(cur);
        }
        List<Node> pool = preferSurface && !onSurface.isEmpty() ? onSurface : reached;
        if (pool.isEmpty()) return null;
        return build(level, spider, pool.get(random.nextInt(pool.size())));
    }

    private static @Nullable List<Step> search(Level level, Spider spider, Vec3 goal, @Nullable BlockPos exact) {
        BlockPos start = startCell(spider);
        if (unloaded(level, start)) return null;

        Search s = new Search(level, spider, start, RANGE, goal);
        Node best = s.first;
        double bestH = s.first.f;
        double startH = bestH;
        int expansions = 0;
        Node cur;

        while (expansions < MAX_EXPANSIONS && (cur = s.poll()) != null) {
            expansions++;
            if (exact != null ? cur.pos.equals(exact) : atGoal(cur.pos, goal)) return build(level, spider, cur);
            double h = heuristic(cur.pos, goal);
            if (h < bestH) {
                bestH = h;
                best = cur;
            }
            s.expand(cur);
        }

        if (exact == null && best != s.first && bestH < startH - 3.0D) return build(level, spider, best);
        return null;
    }

    private static BlockPos startCell(Spider spider) {
        return BlockPos.containing(spider.getX(), spider.getY() + spider.getBbHeight() * 0.5D, spider.getZ());
    }

    private static final class Search {
        final Level level;
        final Spider spider;
        final BlockPos start;
        final int range;
        final @Nullable Vec3 goal;
        final Map<Long, Optional<Step>> steps = new HashMap<>();
        final Map<Long, Node> nodes = new HashMap<>();
        final Set<Long> closed = new HashSet<>();
        final PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble((Node n) -> n.f));
        final Node first;

        Search(Level level, Spider spider, BlockPos start, int range, @Nullable Vec3 goal) {
            this.level = level;
            this.spider = spider;
            this.start = start;
            this.range = range;
            this.goal = goal;
            this.first = new Node(start, new Step(start, spider.position(), Direction.DOWN));
            this.first.f = goal != null ? heuristic(start, goal) : 0.0D;
            this.nodes.put(start.asLong(), this.first);
            this.open.add(this.first);
        }

        @Nullable Node poll() {
            while (!this.open.isEmpty()) {
                Node n = this.open.poll();
                if (this.closed.add(n.pos.asLong())) return n;
            }
            return null;
        }

        void expand(Node cur) {
            double floorCost = this.goal == null ? WANDER_FLOOR_COST : FLOOR_COST;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int axes = (dx != 0 ? 1 : 0) + (dy != 0 ? 1 : 0) + (dz != 0 ? 1 : 0);
                        if (axes == 0 || axes == 3) continue;

                        BlockPos np = cur.pos.offset(dx, dy, dz);
                        if (this.closed.contains(np.asLong())) continue;
                        if (Math.abs(np.getX() - this.start.getX()) > this.range
                                || Math.abs(np.getY() - this.start.getY()) > this.range
                                || Math.abs(np.getZ() - this.start.getZ()) > this.range) continue;
                        if (!cornerClear(this.level, cur.pos, dx, dy, dz)) continue;

                        Step st = stepFor(this.level, this.spider, np, this.steps);
                        if (st == null) continue;

                        double g = cur.g + Math.sqrt(axes) * (st.face() == Direction.DOWN ? floorCost : SURFACE_COST);
                        Node existing = this.nodes.get(np.asLong());
                        if (existing != null && existing.g <= g) continue;

                        Node next = new Node(np, st);
                        next.parent = cur;
                        next.g = g;
                        next.f = g + (this.goal != null ? heuristic(np, this.goal) : 0.0D);
                        this.nodes.put(np.asLong(), next);
                        this.open.add(next);
                    }
                }
            }
        }
    }

    private static List<Step> build(Level level, Spider spider, Node end) {
        List<Step> raw = new ArrayList<>();
        for (Node n = end; n != null; n = n.parent) raw.add(n.step);
        Collections.reverse(raw);
        return withCorners(level, spider, raw);
    }

    private static List<Step> withCorners(Level level, Spider s, List<Step> raw) {
        List<Step> out = new ArrayList<>(raw.size() + 4);
        out.add(raw.get(0));
        for (int i = 1; i < raw.size(); i++) {
            Step a = raw.get(i - 1);
            Step b = raw.get(i);
            if (!legClear(level, s, a.rest(), b.rest())) {
                if (isRamp(a, b)) {
                    out.add(new Step(b.cell(), b.rest(), b.face(), Kind.RAMP));
                    continue;
                }
                Step via = corner(level, s, a, b);
                if (via == null) break;
                out.add(via);
            }
            out.add(b);
        }
        return out;
    }

    private static boolean isRamp(Step a, Step b) {
        return a.face() == Direction.DOWN
                && b.face() == Direction.DOWN
                && Math.abs(b.cell().getY() - a.cell().getY()) == 1
                && (a.cell().getX() != b.cell().getX() || a.cell().getZ() != b.cell().getZ());
    }

    private static @Nullable Step corner(Level level, Spider s, Step a, Step b) {
        if (a.cell().getY() == b.cell().getY()) return null;

        for (double lift : new double[]{CORNER_LIFT, 0.0D}) {
            Vec3 up = new Vec3(a.rest().x, b.rest().y + lift, a.rest().z);
            if (legClear(level, s, a.rest(), up) && legClear(level, s, up, b.rest())) {
                return new Step(a.cell(), up, towards(a.cell(), b.cell(), a.face()), Kind.CORNER);
            }
        }
        for (double lift : new double[]{CORNER_LIFT, 0.0D}) {
            Vec3 across = new Vec3(b.rest().x, a.rest().y + lift, b.rest().z);
            if (legClear(level, s, a.rest(), across) && legClear(level, s, across, b.rest())) {
                return new Step(b.cell(), across, towards(b.cell(), a.cell(), b.face()), Kind.CORNER);
            }
        }
        return null;
    }

    private static Direction towards(BlockPos from, BlockPos to, Direction fallback) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
        if (dz != 0) return dz > 0 ? Direction.SOUTH : Direction.NORTH;
        return fallback;
    }

    static boolean legClear(Level level, Spider s, Vec3 from, Vec3 to) {
        double w = s.getBbWidth() * 0.5D;
        double h = s.getBbHeight();
        Vec3 d = to.subtract(from);
        int n = Math.max(1, (int) Math.ceil(d.length() / 0.25D));
        for (int i = 1; i <= n; i++) {
            Vec3 p = from.add(d.scale((double) i / n));
            AABB box = new AABB(p.x - w, p.y, p.z - w, p.x + w, p.y + h, p.z + w).deflate(1.0E-3D);
            if (!level.noBlockCollision(s, box)) return false;
        }
        return true;
    }

    static boolean runSupported(Level level, Spider s, Vec3 from, Vec3 to, Direction face) {
        Vec3 d = to.subtract(from);
        int n = Math.max(1, (int) Math.ceil(d.length() / 0.5D));
        for (int i = 0; i <= n; i++) {
            Vec3 p = from.add(d.scale((double) i / n));
            BlockPos cell = BlockPos.containing(p.x, p.y + s.getBbHeight() * 0.5D, p.z);
            Step st = computeStep(level, s, cell);
            if (st == null || st.face() != face) return false;
        }
        return true;
    }

    private static boolean atGoal(BlockPos p, Vec3 goal) {
        double dx = p.getX() + 0.5D - goal.x;
        double dz = p.getZ() + 0.5D - goal.z;
        double dy = p.getY() - goal.y;
        return dx * dx + dz * dz <= 2.25D && dy >= -1.5D && dy <= 4.5D;
    }

    private static double heuristic(BlockPos p, Vec3 goal) {
        double dx = p.getX() + 0.5D - goal.x;
        double dy = p.getY() + 0.5D - goal.y;
        double dz = p.getZ() + 0.5D - goal.z;
        return Math.max(0.0D, Math.sqrt(dx * dx + dy * dy + dz * dz) - 1.5D);
    }

    private static boolean cornerClear(Level level, BlockPos from, int dx, int dy, int dz) {
        boolean horizontal = dx != 0 || dz != 0;
        if (dy != 0 && horizontal) {
            return !notPassable(level, from.offset(dx, 0, dz)) || !notPassable(level, from.offset(0, dy, 0));
        }
        if (dx != 0 && notPassable(level, from.offset(dx, 0, 0))) return false;
        if (dy != 0 && notPassable(level, from.offset(0, dy, 0))) return false;
        return dz == 0 || !notPassable(level, from.offset(0, 0, dz));
    }

    private static boolean notPassable(Level level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean sturdy(Level level, BlockPos pos, Direction face) {
        return level.getBlockState(pos).isFaceSturdy(level, pos, face);
    }

    private static @Nullable Step stepFor(Level level, Spider s, BlockPos cell, Map<Long, Optional<Step>> cache) {
        return cache.computeIfAbsent(cell.asLong(), k -> Optional.ofNullable(computeStep(level, s, cell))).orElse(null);
    }

    private static @Nullable Step computeStep(Level level, Spider s, BlockPos cell) {
        if (unloaded(level, cell)) return null;

        BlockState here = level.getBlockState(cell);
        if (!here.getCollisionShape(level, cell).isEmpty() || !here.getFluidState().isEmpty()) return null;

        boolean down = sturdy(level, cell.below(), Direction.UP);
        boolean up = sturdy(level, cell.above(), Direction.DOWN);
        boolean east = sturdy(level, cell.east(), Direction.WEST);
        boolean west = sturdy(level, cell.west(), Direction.EAST);
        boolean south = sturdy(level, cell.south(), Direction.NORTH);
        boolean north = sturdy(level, cell.north(), Direction.SOUTH);

        Direction face;
        if (down) face = Direction.DOWN;
        else if (up) face = Direction.UP;
        else if (east) face = Direction.EAST;
        else if (west) face = Direction.WEST;
        else if (south) face = Direction.SOUTH;
        else if (north) face = Direction.NORTH;
        else return null;

        double w = s.getBbWidth() * 0.5D;
        double h = s.getBbHeight();
        double x = cell.getX() + 0.5D;
        double z = cell.getZ() + 0.5D;
        double y = cell.getY();
        if (east) x = cell.getX() + 1.0D - w;
        else if (west) x = cell.getX() + w;
        if (south) z = cell.getZ() + 1.0D - w;
        else if (north) z = cell.getZ() + w;
        if (!down && up) y = cell.getY() + 1.0D - h;

        AABB box = new AABB(x - w, y, z - w, x + w, y + h, z + w).deflate(1.0E-3D);
        if (!level.noBlockCollision(s, box)) return null;

        return new Step(cell, new Vec3(x, y, z), face);
    }

    private static boolean unloaded(Level level, BlockPos pos) {
        return level.getChunk(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()),
                ChunkStatus.FULL,
                false) == null;
    }
}