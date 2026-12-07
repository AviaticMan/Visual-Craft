package com.example.visualcraft.block;

import com.example.visualcraft.client.ClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Wall-mounted display block that connects adjacent coplanar blocks into a
 * rectangular multi-block screen.
 */
public class DisplayBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    private static final int MAX_SCREEN_BLOCKS = 4096;

    // Matches the 8-pixel deep Blockbench models rotated per horizontal facing.
    private static final VoxelShape SHAPE_NORTH = Block.box(0, 0, 8, 16, 16, 16);
    private static final VoxelShape SHAPE_EAST = Block.box(0, 0, 0, 8, 16, 16);
    private static final VoxelShape SHAPE_SOUTH = Block.box(0, 0, 0, 16, 16, 8);
    private static final VoxelShape SHAPE_WEST = Block.box(8, 0, 0, 16, 16, 16);

    public DisplayBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PART, Part.SINGLE));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DisplayBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(PART, Part.SINGLE);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case EAST -> SHAPE_EAST;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                 Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide && level.getBlockEntity(pos) instanceof DisplayBlockEntity be) {
            ClientHooks.openDisplayScreen(pos, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && !oldState.is(this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos,
                                Block neighborBlock, BlockPos neighborPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, isMoving);
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof DisplayBlockEntity be) {
                BlockPos master = be.getMasterPos();
                if (master != null) {
                    if (level.isClientSide) {
                        ClientHooks.stopVideo(master);
                    } else if (level.getBlockEntity(master) instanceof DisplayBlockEntity masterBe) {
                        masterBe.setPlaybackState(masterBe.getUrl(), false, false);
                    }
                }
            }

            if (!level.isClientSide) {
                for (Direction dir : screenPlaneDirections(state.getValue(FACING))) {
                    BlockPos neighborPos = pos.relative(dir);
                    if (level.getBlockState(neighborPos).is(this)) {
                        level.scheduleTick(neighborPos, this, 1);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        rebuildScreen(level, pos);
    }

    private void rebuildScreen(ServerLevel level, BlockPos start) {
        BlockState startState = level.getBlockState(start);
        if (!startState.is(this)) {
            return;
        }

        Direction facing = startState.getValue(FACING);
        Direction right = facing.getCounterClockWise();
        Direction[] planeDirs = screenPlaneDirections(facing);

        Set<BlockPos> component = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start.immutable());

        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            if (!component.add(current)) {
                continue;
            }
            if (component.size() > MAX_SCREEN_BLOCKS) {
                return;
            }

            for (Direction dir : planeDirs) {
                BlockPos next = current.relative(dir);
                BlockState nextState = level.getBlockState(next);
                if (nextState.is(this) && nextState.getValue(FACING) == facing && !component.contains(next)) {
                    queue.addLast(next);
                }
            }
        }

        int minCol = Integer.MAX_VALUE;
        int maxCol = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (BlockPos tile : component) {
            int col = getColumn(tile, right);
            minCol = Math.min(minCol, col);
            maxCol = Math.max(maxCol, col);
            minY = Math.min(minY, tile.getY());
            maxY = Math.max(maxY, tile.getY());
        }

        int width = maxCol - minCol + 1;
        int height = maxY - minY + 1;
        boolean completeRectangle = (long) width * height == component.size();
        boolean isMultiGrid = completeRectangle && width >= 2 && height >= 2;
        BlockPos masterPos = null;

        for (BlockPos tile : component) {
            int col = getColumn(tile, right) - minCol;
            int row = maxY - tile.getY();

            Part desiredPart = isMultiGrid ? resolveGridPart(col, row, width, height) : Part.SINGLE;
            BlockState currentState = level.getBlockState(tile);
            if (currentState.getValue(PART) != desiredPart) {
                level.setBlock(tile, currentState.setValue(PART, desiredPart), Block.UPDATE_CLIENTS);
            }

            if (isMultiGrid && col == 0 && row == 0) {
                masterPos = tile.immutable();
            }
        }

        for (BlockPos tile : component) {
            if (!(level.getBlockEntity(tile) instanceof DisplayBlockEntity be)) {
                continue;
            }
            if (isMultiGrid && masterPos != null) {
                int col = getColumn(tile, right) - minCol;
                int row = maxY - tile.getY();
                be.setScreenData(masterPos, col, row, width, height);
            } else if (component.size() == 1) {
                be.setScreenData(tile.immutable(), 0, 0, 1, 1);
            } else {
                be.setScreenData(null, 0, 0, 0, 0);
            }
        }
    }

    private static Direction[] screenPlaneDirections(Direction facing) {
        Direction right = facing.getCounterClockWise();
        return new Direction[]{Direction.UP, Direction.DOWN, right, right.getOpposite()};
    }

    private static int getColumn(BlockPos pos, Direction right) {
        return pos.getX() * right.getStepX() + pos.getZ() * right.getStepZ();
    }

    private static Part resolveGridPart(int col, int row, int width, int height) {
        boolean top = row == 0;
        boolean bottom = row == height - 1;
        boolean left = col == 0;
        boolean right = col == width - 1;

        if (top && left) return Part.TOP_LEFT;
        if (top && right) return Part.TOP_RIGHT;
        if (bottom && left) return Part.BOTTOM_LEFT;
        if (bottom && right) return Part.BOTTOM_RIGHT;
        if (top) return Part.TOP;
        if (bottom) return Part.BOTTOM;
        if (left) return Part.LEFT;
        if (right) return Part.RIGHT;
        return Part.CENTER;
    }

    public enum Part implements StringRepresentable {
        SINGLE("single"),
        TOP_LEFT("top_left"),
        TOP("top"),
        TOP_RIGHT("top_right"),
        LEFT("left"),
        CENTER("center"),
        RIGHT("right"),
        BOTTOM_LEFT("bottom_left"),
        BOTTOM("bottom"),
        BOTTOM_RIGHT("bottom_right");

        private final String name;

        Part(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }
}
