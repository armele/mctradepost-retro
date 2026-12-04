package com.deathfrog.mctradepost.core.entity.ai.workers.trade;

import java.util.Objects;

import javax.annotation.Nonnull;

import com.deathfrog.mctradepost.api.util.BuildingUtil;
import com.deathfrog.mctradepost.api.trade.ITradeEndpoint;
import com.deathfrog.mctradepost.api.trade.TradeEndpointKind;
import com.deathfrog.mctradepost.api.trade.TradeEndpointDescriptor;
import com.deathfrog.mctradepost.api.trade.TradeEndpointRegistry;
import com.deathfrog.mctradepost.api.util.NullnessBridge;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingOutpost;
import com.deathfrog.mctradepost.core.colony.buildings.workerbuildings.BuildingStation;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.BlockPosUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public class StationData
{

    private static final String TAG_OUTPOST = "outpost";
    private static final String TAG_ENDPOINT_KIND = "endpointKind";
    public static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    @SuppressWarnings("null")
    public static final @Nonnull StationData EMPTY =
        new StationData(ResourceKey.create(NullnessBridge.assumeNonnull(Registries.DIMENSION), NullnessBridge.assumeNonnull(OVERWORLD)),
            -1,
            BlockPos.ZERO);

    public enum TrackConnectionStatus
    {
        CONNECTED, DISCONNECTED, UNKNOWN
    }

    private @Nonnull BlockPos buildingposition;
    private int colonyId = -1;
    private @Nonnull ResourceKey<Level> dimension;
    private @Nonnull TradeEndpointKind endpointKind;
    private boolean outpost;
    private boolean outpostKnown;

    /**
     * Captures the identity and type of a trade-capable building.
     *
     * @param building building to describe
     */
    @SuppressWarnings("null")
    public StationData(@Nonnull ITradeCapable building)
    {
        this.buildingposition = building.getPosition();
        colonyId = building.getColony().getID();
        dimension = building.getColony().getDimension();
        endpointKind = TradeEndpointKind.NATIVE_COLONY;
        outpost = building instanceof BuildingOutpost;
        outpostKnown = true;
    }

    /**
     * Creates station data when only its persistent identity is available.
     *
     * @param dimension building dimension
     * @param colonyId owning colony identifier
     * @param buildingpos building position
     */
    public StationData(@Nonnull ResourceKey<Level> dimension, int colonyId, @Nonnull BlockPos buildingpos)
    {
        this.dimension = dimension;
        this.colonyId = colonyId;
        this.buildingposition = buildingpos;
        this.endpointKind = TradeEndpointKind.NATIVE_COLONY;
        this.outpost = false;
        this.outpostKnown = false;
    }

    @SuppressWarnings("null")
    private StationData(@Nonnull GlobalPos identity, @Nonnull TradeEndpointKind endpointKind)
    {
        this.dimension = identity.dimension();
        this.buildingposition = identity.pos();
        this.endpointKind = endpointKind;
        this.colonyId = -1;
        this.outpost = false;
        this.outpostKnown = endpointKind == TradeEndpointKind.REGISTERED;
    }

    /**
     * Creates persisted station data for an externally registered endpoint.
     *
     * @param identity dimension-qualified endpoint position
     * @return registered endpoint station data
     */
    public static @Nonnull StationData forRegisteredEndpoint(@Nonnull GlobalPos identity)
    {
        return new StationData(identity, TradeEndpointKind.REGISTERED);
    }

    /**
     * Retrieves the station that this StationData object refers to.
     *
     * @return the station that this StationData object refers to.
     */
    public ITradeCapable getStation()
    {
        if (endpointKind == TradeEndpointKind.REGISTERED)
        {
            return null;
        }
        if (ServerLifecycleHooks.getCurrentServer() == null)
        {
            // Safeguard against possible NPE in getColonyByPosFromDim
            BuildingStation.LOGGER.warn("No colony identifiable from dimension {} and position {} due to null server (this seems bad).", dimension, buildingposition);
            return null;
        }

        IColony colony = IColonyManager.getInstance().getColonyByPosFromDim(dimension, buildingposition);
        if (colony == null)
        {
            BuildingStation.LOGGER.warn("No colony identifiable from dimension {} and position {}.", dimension, buildingposition);
            return null;
        }

        ITradeCapable station = (ITradeCapable) colony.getServerBuildingManager().getBuilding(buildingposition);

        return station;
    }

    /**
     * Resolves either a native MineColonies station or a live adapter endpoint.
     *
     * @return resolved endpoint, or {@code null} when it is missing or not yet registered
     */
    public ITradeEndpoint getEndpoint()
    {
        if (endpointKind == TradeEndpointKind.REGISTERED)
        {
            return TradeEndpointRegistry.resolve(getGlobalPosition());
        }
        return getStation();
    }

    /**
     * Reports whether this identity belongs to an adapter rather than a native MineColonies building.
     *
     * @return {@code true} for explicitly registered endpoint identities
     */
    public boolean isAdapterEndpoint()
    {
        return endpointKind == TradeEndpointKind.REGISTERED;
    }

    /**
     * Returns the explicit persisted endpoint classification.
     *
     * @return endpoint classification
     */
    public @Nonnull TradeEndpointKind getEndpointKind()
    {
        return endpointKind;
    }

    /**
     * Determines whether the station associated with this StationData object is an outpost (i.e. a BuildingOutpost).
     *
     * @return true if the station is an outpost, false if not.
     */
    public boolean isOutpost()
    {
        if (!outpostKnown)
        {
            outpost = getStation() instanceof BuildingOutpost;
            outpostKnown = true;
        }
        return outpost;
    }

    /**
     * Retrieves the dimension of the colony associated with this station.
     * 
     * @return the dimension of the colony associated with this station.
     */
    public ResourceKey<Level> getDimension()
    {
        return dimension;
    }

    /**
     * Returns the dimension-qualified building position used to identify this destination.
     *
     * @return dimension-qualified building position
     */
    public @Nonnull DimPos getDimensionalPosition()
    {
        return new DimPos(dimension, buildingposition);
    }

    /**
     * Returns the canonical dimension-qualified endpoint identity.
     *
     * @return endpoint identity
     */
    @SuppressWarnings("null")
    public @Nonnull GlobalPos getGlobalPosition()
    {
        return GlobalPos.of(dimension, buildingposition);
    }

    /**
     * Retrieves the ID of the colony associated with this station.
     *
     * @return the colony ID.
     */
    public int getColonyId()
    {
        return colonyId;
    }

    /**
     * Retrieves the BlockPos of this station.
     * 
     * @return the BlockPos of this station.
     */
    public BlockPos getBuildingPosition()
    {
        return buildingposition;
    }

    /**
     * Retrieves the BlockPos of the starting point of the track associated with this station.
     * 
     * @return the BlockPos of the track associated with this station.
     */
    public BlockPos getRailStartPosition()
    {
        ITradeEndpoint building = getEndpoint();
        if (building != null)
        {
            return building.getRailStartPosition();
        }
        if (isAdapterEndpoint())
        {
            TradeEndpointDescriptor descriptor = TradeEndpointRegistry.getDescriptor(getGlobalPosition());
            if (descriptor != null)
            {
                return descriptor.routeAnchor();
            }
        }
        return BlockPos.ZERO;
    }

    /**
     * Serializes the station data to NBT. The tag contains the following information: - The track connection status, which is one of
     * CONNECTED, DISCONNECTED, or UNKNOWN. - The position of the station, as a set of integers containing the x, y, and z coordinates
     * of the station's block position. - The game time at which the track connection status was last updated, in milliseconds.
     *
     * @return the serialized NBT tag.
     */
    public @Nonnull CompoundTag toNBT()
    {
        CompoundTag tag = new CompoundTag();

        tag.putString(BuildingUtil.TAG_DIMENSION, dimension.location().toString() + "");
        tag.putInt("colonyId", colonyId);
        tag.putString(TAG_ENDPOINT_KIND, endpointKind.getSerializedName() + "");
        tag.putBoolean(TAG_OUTPOST, outpost);

        BlockPosUtil.write(tag, "buildingposition", buildingposition);

        return tag;
    }

    /**
     * Deserializes the station data from NBT. The tag is expected to contain the following information: - The track connection status,
     * which is one of CONNECTED, DISCONNECTED, or UNKNOWN, as a string. - The position of the station, as a set of integers containing
     * the x, y, and z coordinates of the station's block position. - The game time at which the track connection status was last
     * updated, in milliseconds.
     *
     * @param tag   The tag containing the serialized station data.
     * @return The deserialized station data.
     */
    @SuppressWarnings("null")
    public static StationData fromNBT(CompoundTag tag)
    {
        BlockPos buildingposition = BlockPos.ZERO;
        StationData data = null;
        int colonyId = -1;

        if (tag.contains("colonyId"))
        {
            colonyId = tag.getInt("colonyId");
        }

        buildingposition = BlockPosUtil.read(tag, "buildingposition");

        if (buildingposition == null || BlockPos.ZERO.equals(buildingposition))
        {
            BuildingStation.LOGGER.warn("Failed to deserialize station positions from tag: {} - no position found.", tag);
            return null;
        }

        String dimension = tag.getString(BuildingUtil.TAG_DIMENSION) + "";
        ResourceLocation level = ResourceLocation.parse(dimension);

        ResourceKey<Level> levelKey = ResourceKey.create(NullnessBridge.assumeNonnull(Registries.DIMENSION), NullnessBridge.requireNonnull(level, "Null dimension: " + dimension));

        TradeEndpointKind endpointKind = TradeEndpointKind.NATIVE_COLONY;
        if (tag.contains(TAG_ENDPOINT_KIND))
        {
            endpointKind = TradeEndpointKind.fromSerializedName(tag.getString(TAG_ENDPOINT_KIND));
            if (endpointKind == null)
            {
                BuildingStation.LOGGER.warn("Failed to deserialize station data from tag: {} - unknown endpoint kind.", tag);
                return null;
            }
        }
        else if (colonyId < -1)
        {
            BuildingStation.LOGGER.warn("Discarding unsupported legacy registered endpoint data: {}.", tag);
            return null;
        }

        data = endpointKind == TradeEndpointKind.REGISTERED
            ? StationData.forRegisteredEndpoint(GlobalPos.of(levelKey, buildingposition))
            : new StationData(levelKey, colonyId, buildingposition);
        if (tag.contains(TAG_OUTPOST))
        {
            data.outpost = tag.getBoolean(TAG_OUTPOST);
            data.outpostKnown = true;
        }

        // BuildingStation.LOGGER.info("Deserialized station data: {}", data);

        return data;
    }

    /**
     * Returns a string representation of the object.
     *
     * @return a string representation of the object.
     */
    @Override
    public String toString()
    {
        return "StationData {" + "colonyId = " +
            colonyId +
            ", endpointKind = " +
            endpointKind +
            ", dimension = " +
            dimension +
            ", buildingposition = " +
            buildingposition +
            '}';
    }

    /**
     * Compares this StationData object to another object for equality. Two StationData objects are considered equal if they have the
     * same dimension and building position. Endpoint kind and native metadata do not create a second endpoint at one position.
     *
     * @param obj the object to compare for equality.
     * @return true if the specified object is equal to this StationData; false otherwise.
     */
    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }
        if (obj == null || getClass() != obj.getClass())
        {
            return false;
        }
        StationData that = (StationData) obj;
        return Objects.equals(buildingposition, that.buildingposition) && Objects.equals(dimension, that.dimension);
    }

    /**
     * Returns a hash code value for the object. This method is supported for the benefit of hash tables such as those provided by
     * {@link java.util.HashMap}.
     * <p>The general contract of <code>hashCode</code> is:
     * <ul>
     * <li>Whenever <code>it1.equals(it2)</code> is <code>true</code>, then <code>it1.hashCode()==it2.hashCode()</code> must also be
     * <code>true</code>.</li>
     * <li>Whenever <code>it1.hashCode()==it2.hashCode()</code> is <code>true</code>, then <code>it1.equals(it2)</code> must also be
     * <code>true</code>.</li>
     * </ul>
     * <p>The hashcode combines the building position and dimension that form the endpoint identity.
     * 
     * @return a hash code value for the object.
     */
    @Override
    public int hashCode()
    {
        return Objects.hash(buildingposition, dimension);
    }
}
