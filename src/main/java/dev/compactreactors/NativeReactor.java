package dev.compactreactors;
import java.util.List;
import erogenousbeef.bigreactors.common.BigReactors;
import erogenousbeef.bigreactors.common.multiblock.MultiblockReactor;
import erogenousbeef.bigreactors.common.multiblock.tileentity.TileEntityReactorPartBase;
import erogenousbeef.bigreactors.common.multiblock.tileentity.TileEntityReactorAccessPort;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeChunkManager;
final class NativeReactor implements PocketOperation.Step {
 private final ReactorTile owner;
 private ForgeChunkManager.Ticket ticket;
 private WorldServer world;
 private int x,z;
 private int controllerIndex=-1;
 private final java.util.List<Integer> accessIndices=new java.util.ArrayList<Integer>();
 NativeReactor(ReactorTile owner) { this.owner=owner; }
 private int indexCursor;
 // The layout is locked while deployed. Fuel and waste may change, so avoid a live iterator.
 boolean indexLayout() {
  if(indexCursor>=PocketLayout.CELLS) return true;
  for(int n=0;n<256;n++) {
   Integer slot=owner.nextLayoutSlot(indexCursor);
   if(slot==null) { indexCursor=PocketLayout.CELLS; return true; }
   ItemStack stack=owner.getStackInSlot(slot);
   if(controllerIndex<0 && Parts.part(stack,1)) controllerIndex=slot;
   if(Parts.part(stack,4)) accessIndices.add(slot);
   indexCursor=slot+1;
  }
  return indexCursor>=PocketLayout.CELLS;
 }
 boolean connect() {
  if(owner.pocket<0) { owner.pocket=PocketIds.allocate(); owner.markDirty(); }
  if(world==null) {
   if(DimensionManager.getWorld(CompactReactors.dimension)==null) DimensionManager.initDimension(CompactReactors.dimension);
   world=DimensionManager.getWorld(CompactReactors.dimension);
   if(world==null) return false;
   int cx=PocketLayout.serviceChunkX(owner.pocket,owner.largePocket), cz=PocketLayout.serviceChunkZ(owner.pocket,owner.largePocket);
   x=cx*16+4; z=cz*16+4;
   ticket=ForgeChunkManager.requestTicket(CompactReactors.instance,world,ForgeChunkManager.Type.NORMAL);
   if(ticket==null) { world=null; return false; }
   int spanX=PocketLayout.chunkSpan(owner.sizeX()),spanZ=PocketLayout.chunkSpan(owner.sizeZ());
   if(ticket.getChunkListDepth()>0 && spanX*spanZ>ticket.getChunkListDepth()) { ForgeChunkManager.releaseTicket(ticket); ticket=null; world=null; return false; }
   for(int dz=0;dz<spanZ;dz++) for(int dx=0;dx<spanX;dx++) ForgeChunkManager.forceChunk(ticket,new ChunkCoordIntPair(cx+dx,cz+dz));
  }
  return true;
 }
 MultiblockReactor controller() {
  if(world==null) return null;
  if(controllerIndex>=0) { int i=controllerIndex;
   TileEntity t=world.getTileEntity(x+PocketLayout.x(i),64+PocketLayout.y(i),z+PocketLayout.z(i));
   if(t instanceof TileEntityReactorPartBase) {
    MultiblockReactor r=((TileEntityReactorPartBase)t).getReactorController(); if(r!=null) return r;
   }
  }
  return null;
 }
 private java.util.List<TileEntityReactorAccessPort> ports() {
  java.util.List<TileEntityReactorAccessPort> ports=new java.util.ArrayList<TileEntityReactorAccessPort>();
  if(world!=null) for(int i:accessIndices) {
   TileEntity t=world.getTileEntity(x+PocketLayout.x(i),64+PocketLayout.y(i),z+PocketLayout.z(i));
   if(t instanceof TileEntityReactorAccessPort) ports.add((TileEntityReactorAccessPort)t);
  }
  return ports;
 }
 @Override public boolean visit(int phase,int slot) {
  int bx=x+PocketLayout.x(slot), by=64+PocketLayout.y(slot), bz=z+PocketLayout.z(slot);
  if(phase==PocketOperation.CLEAR)
   return world.getBlock(bx,by,bz)==Blocks.air || world.setBlockToAir(bx,by,bz);
  ItemStack stack=owner.getStackInSlot(slot);
  Block liquid=LiquidCoolants.blockForCell(stack);
  if(phase==PocketOperation.LIQUIDS) {
   if(liquid==null) return true;
   return place(bx,by,bz,liquid,0);
  }
  if(stack==null || liquid!=null) return place(bx,by,bz,Blocks.air,0);
  return place(bx,by,bz,Block.getBlockFromItem(stack.getItem()),stack.getItem().getMetadata(stack.getItemDamage()));
 }
 private boolean place(int bx,int by,int bz,Block block,int meta) {
  return (world.getBlock(bx,by,bz)==block && world.getBlockMetadata(bx,by,bz)==meta)
      || world.setBlock(bx,by,bz,block,meta,3);
 }
 void transfer() {
  for(TileEntityReactorAccessPort p:ports()) {
  ItemStack in=owner.getStackInSlot(PocketLayout.FUEL), target=p.getStackInSlot(0);
  if(in!=null && p.isItemValidForSlot(0,in) && (target==null || same(in,target))) {
   int n=Math.min(in.stackSize,target==null?Math.min(64,in.getMaxStackSize()):Math.min(64,target.getMaxStackSize())-target.stackSize);
   if(n>0) { if(target==null) { target=in.copy(); target.stackSize=n; } else target.stackSize+=n;
    owner.decrStackSize(PocketLayout.FUEL,n); p.setInventorySlotContents(0,target); p.markDirty(); }
  }
  ItemStack out=p.getStackInSlot(1), dest=owner.getStackInSlot(PocketLayout.WASTE);
  if(out!=null && (dest==null || same(out,dest))) {
   int n=Math.min(out.stackSize,dest==null?Math.min(64,out.getMaxStackSize()):Math.min(64,dest.getMaxStackSize())-dest.stackSize);
   if(n>0) { ItemStack moved=p.decrStackSize(1,n); if(dest==null) owner.setInventorySlotContents(PocketLayout.WASTE,moved); else { dest.stackSize+=n; owner.markDirty(); } p.markDirty(); }
  }
 }
 }
 private boolean same(ItemStack a,ItemStack b) { return a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a,b); }
 // Drain native inventories before removing the service structure. BR owns tank accounting.
 @Override public boolean drain() {
  MultiblockReactor r=controller();
  if(r==null && (owner.fuel>0 || owner.waste>0)) return false;
  java.util.List<TileEntityReactorAccessPort> ports=ports();
  if(r!=null) {
   r.setActive(false);
   // BR 0.4.3A only falls back to inlet ports when no target is specified.
   r.ejectWaste(false,null);
   if(!drainPorts(ports)) return false;
   r.ejectFuel(false,null);
   if(!drainPorts(ports)) return false;
   // Continue next tick if there are still complete ingots in the native tanks.
   if(r.getFuelAmount()>=1000 || r.getWasteAmount()>=1000) return false;
   r.ejectWaste(true,null);
   r.ejectFuel(true,null);
  }
  return drainPorts(ports);
 }
 private boolean drainPorts(List<TileEntityReactorAccessPort> ports) {
  for(TileEntityReactorAccessPort p:ports) {
   for(int i=0;i<p.getSizeInventory();i++) {
    ItemStack s=p.getStackInSlot(i);
    if(s!=null) {
     if(!owner.tryDrop(s)) return false;
     p.setInventorySlotContents(i,null);
     p.markDirty();
    }
   }
  }
  return true;
 }
 void markDirty() {
  if(world!=null) for(int dz=0;dz<PocketLayout.chunkSpan(owner.sizeZ());dz++) for(int dx=0;dx<PocketLayout.chunkSpan(owner.sizeX());dx++) world.getChunkFromBlockCoords(x+dx*16,z+dz*16).setChunkModified();
 }
 void close() {
  MultiblockReactor r=controller(); if(r!=null) { r.setActive(false); markDirty(); }
  if(ticket!=null) ForgeChunkManager.releaseTicket(ticket);
  ticket=null; world=null; indexCursor=0; controllerIndex=-1; accessIndices.clear();
 }
 static class RestoreTickets implements ForgeChunkManager.LoadingCallback {
  @Override public void ticketsLoaded(List<ForgeChunkManager.Ticket> tickets,World w) {
   for(ForgeChunkManager.Ticket t:tickets) ForgeChunkManager.releaseTicket(t);
  }
 }
}
