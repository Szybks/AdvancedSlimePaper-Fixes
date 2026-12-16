package io.papermc.paper.bomisu;

import com.infernalsuite.asp.level.BomisuMsptGovernor;
import com.infernalsuite.asp.level.PlayerOcclusion;
import java.util.Deque;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.support.environment.VanillaFeature;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@VanillaFeature
class PlayerOcclusionTest {
    private final PlayerOcclusion occlusion = new PlayerOcclusion();
    private final ServerLevel level = mock(ServerLevel.class);
    private final ServerPlayer viewer = player(1);

    private ServerPlayer player(int id) {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.getId()).thenReturn(id);
        when(player.level()).thenReturn(level);
        when(player.isDiscrete()).thenReturn(true);
        return player;
    }

    private int backlog() throws ReflectiveOperationException {
        var field = PlayerOcclusion.class.getDeclaredField("pending");
        field.setAccessible(true);
        return ((Deque<?>) field.get(occlusion)).size();
    }

    @Test
    void pausedQueueReleasesDepartedPlayersWithoutWaitingForRecovery() throws Exception {
        try (var governor = mockStatic(BomisuMsptGovernor.class)) {
            governor.when(BomisuMsptGovernor::occlusionBudgetScale).thenReturn(0.0);
            for (int cycle = 0; cycle < 5; cycle++) {
                var target = player(2 + cycle);
                occlusion.beginTick(level);
                occlusion.visible(viewer, target);
                occlusion.visible(viewer, player(100 + cycle)); // out of tracking range next tick
                assertEquals(2, backlog());
                for (int i = 1; i < 19; i++) {
                    occlusion.beginTick(level);
                    occlusion.visible(viewer, target);
                }
                when(target.isRemoved()).thenReturn(true);
                occlusion.beginTick(level);
                assertEquals(0, backlog());
            }
        }
    }

    @Test
    void replacementWithSameIdSurvivesSweepAndResumesGeometryChecks() throws Exception {
        try (var governor = mockStatic(BomisuMsptGovernor.class)) {
            governor.when(BomisuMsptGovernor::occlusionBudgetScale).thenReturn(0.0);
            occlusion.beginTick(level);
            occlusion.visible(viewer, player(2));
            var replacement = player(2);
            when(viewer.getEyePosition()).thenReturn(Vec3.ZERO);
            when(replacement.getBoundingBox()).thenReturn(new AABB(-1, -1, -1, 1, 1, 1));
            for (int i = 1; i < 20; i++) {
                occlusion.beginTick(level);
                assertFalse(occlusion.visible(viewer, replacement));
            }
            assertEquals(1, backlog());
            governor.when(BomisuMsptGovernor::occlusionBudgetScale).thenReturn(1.0);
            occlusion.beginTick(level);
            assertEquals(0, backlog());
            assertTrue(occlusion.visible(viewer, replacement));
        }
    }
}
