package io.github.nicolasgoyon.cartofold.paper;

import io.github.nicolasgoyon.cartofold.Cartofold;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The next id of a survey map, in the storage of the Overworld. */
final class SurveyMapCounter extends SavedData {
    /** The type of the data: the file {@code data/cartofold/survey_maps.dat}. */
    private static final SavedDataType<SurveyMapCounter> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "survey_maps"), SurveyMapCounter::new,
            CompoundTag.CODEC.xmap(SurveyMapCounter::load, SurveyMapCounter::save));
    private int next;

    static SurveyMapCounter get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** Gives a new id. */
    SurveyMapId next() {
        setDirty();
        return new SurveyMapId(next++);
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Next", next);
        return tag;
    }

    private static SurveyMapCounter load(CompoundTag tag) {
        SurveyMapCounter counter = new SurveyMapCounter();
        counter.next = tag.getIntOr("Next", 0);
        return counter;
    }
}
