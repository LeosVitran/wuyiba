package com.wuyiba.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record ShameData(Kind kind, String victorName) {
    public static final ShameData NONE = new ShameData(Kind.NONE, "");

    public static final Codec<ShameData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(Kind::byName, Kind::getSerializedName).fieldOf("kind").forGetter(ShameData::kind),
            Codec.STRING.optionalFieldOf("victor_name", "").forGetter(ShameData::victorName)
    ).apply(instance, ShameData::new));

    public static final StreamCodec<FriendlyByteBuf, ShameData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(Kind::byOrdinal, Enum::ordinal), ShameData::kind,
            ByteBufCodecs.STRING_UTF8, ShameData::victorName,
            ShameData::new
    );

    public enum Kind {
        NONE("none"),
        CAT("cat"),
        PLAYER("player");

        private final String serializedName;

        Kind(String serializedName) {
            this.serializedName = serializedName;
        }

        public String getSerializedName() {
            return serializedName;
        }

        public static Kind byName(String name) {
            for (Kind k : values()) {
                if (k.serializedName.equals(name)) {
                    return k;
                }
            }
            return NONE;
        }

        public static Kind byOrdinal(int ord) {
            Kind[] vals = values();
            return (ord >= 0 && ord < vals.length) ? vals[ord] : NONE;
        }
    }

    public static ShameData byCat() {
        return new ShameData(Kind.CAT, "");
    }

    public static ShameData byPlayer(String victorName) {
        return new ShameData(Kind.PLAYER, victorName == null ? "未知高手" : victorName);
    }

    public boolean hasShame() {
        return kind != Kind.NONE;
    }

    /**
     * Beating a wild cat always clears any shame title.
     */
    public boolean isClearedByCatWin() {
        return hasShame();
    }

    /**
     * Beating another player clears player-inflicted shame; cat shame requires beating a cat!
     */
    public boolean isClearedByPvpWin() {
        return kind == Kind.PLAYER;
    }

    public Component getDisplayComponent() {
        return switch (kind) {
            case NONE -> Component.empty();
            case CAT -> Component.translatable("wuyiba.shame.cat");
            case PLAYER -> Component.translatable("wuyiba.shame.player", victorName);
        };
    }
}
