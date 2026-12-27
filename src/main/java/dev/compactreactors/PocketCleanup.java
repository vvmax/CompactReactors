package dev.compactreactors;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import java.util.ArrayDeque;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraftforge.event.world.WorldEvent;

/** Keep service coordinates and unreturned stacks even when the outer block is broken. */
public final class PocketCleanup extends WorldSavedData {
    private static final String KEY="compactreactors_cleanup";
    private final ArrayDeque<ReactorTile> pending=new ArrayDeque<ReactorTile>();
    public PocketCleanup(String name) { super(name); }

    private static PocketCleanup get(World world) {
        PocketCleanup data=(PocketCleanup)world.perWorldStorage.loadData(PocketCleanup.class,KEY);
        if (data==null) {
            data=new PocketCleanup(KEY);
            world.perWorldStorage.setData(KEY,data);
        }
        return data;
    }

    static void enqueue(ReactorTile tile) {
        PocketCleanup data=get(tile.getWorldObj());
        data.pending.addLast(tile);
        data.markDirty();
    }

    private void run(World world) {
        int count=Math.min(2,pending.size());
        for (int i=0;i<count;i++) {
            ReactorTile tile=pending.removeFirst();
            boolean done=false;
            try {
                tile.setWorldObj(world);
                if (!world.blockExists(tile.xCoord,tile.yCoord,tile.zCoord)) {
                    tile.releaseBridge();
                    continue;
                }
                done=tile.cleanup();
                markDirty();
            } finally {
                if (!done) pending.addLast(tile);
                else tile.releaseBridge();
            }
        }
    }

    @Override public void writeToNBT(NBTTagCompound n) {
        NBTTagList jobs=new NBTTagList();
        for (ReactorTile tile:pending) {
            NBTTagCompound entry=new NBTTagCompound();
            tile.writeToNBT(entry);
            entry.setBoolean("Advanced",tile.isAdvanced());
            jobs.appendTag(entry);
        }
        n.setTag("Jobs",jobs);
    }

    @Override public void readFromNBT(NBTTagCompound n) {
        pending.clear();
        NBTTagList jobs=n.getTagList("Jobs",10);
        for(int i=0;i<jobs.tagCount();i++) {
            NBTTagCompound entry=jobs.getCompoundTagAt(i);
            ReactorTile tile=entry.getBoolean("Advanced") ? new AdvancedReactorTile() : new ReactorTile();
            tile.readFromNBT(entry);
            pending.addLast(tile);
        }
    }

    public static final class Ticker {
        @SubscribeEvent public void tick(TickEvent.WorldTickEvent event) {
            if (!event.world.isRemote && event.phase==TickEvent.Phase.END
                    && event.world.provider.dimensionId!=CompactReactors.dimension)
                get(event.world).run(event.world);
        }

        @SubscribeEvent public void unload(WorldEvent.Unload event) {
            if (!event.world.isRemote && event.world.provider.dimensionId!=CompactReactors.dimension)
                for(ReactorTile tile:get(event.world).pending) tile.releaseBridge();
        }
    }
}
