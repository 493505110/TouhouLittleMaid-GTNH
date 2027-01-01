package com.github.tartaricacid.touhoulittlemaid.util;

import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position;

/**
 * PORT: upstream {@code util/CChessUtil}. The 1.20 helpers take a
 * {@code Vec3}; 1.7.10 passes local x/z doubles because {@code Vec3} has a
 * different shape.
 */
public final class CChessUtil {

    public static final String INIT = "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR";

    private CChessUtil() {}

    public static boolean isClickResetArea(double x, double z) {
        if (1.199 < x && x < 1.431) {
            return (0.464 < z && z < 1.061) || (-1.061 < z && z < -0.464);
        }
        return false;
    }

    public static int getClickPosition(double clickX, double clickZ) {
        double x = (clickX + 1.365) / 0.304;
        double z = (clickZ + 1.370) / 0.304;
        int xRound = (int) Math.round(x);
        int zRound = (int) Math.round(z);
        double xAbs = Math.abs(xRound - x);
        double zAbs = Math.abs(zRound - z);

        if (xAbs < 0.3 && zAbs < 0.3) {
            xRound += Position.FILE_LEFT;
            zRound += Position.RANK_TOP;
            if (xRound <= Position.FILE_RIGHT && zRound <= Position.RANK_BOTTOM) {
                return Position.COORD_XY(xRound, zRound);
            }
        }
        return -1;
    }

    public static boolean isRed(byte piecesIndex) {
        return (piecesIndex & 8) == 8;
    }

    public static boolean isBlack(byte piecesIndex) {
        return (piecesIndex & 16) == 16;
    }

    public static boolean isPlayer(Position position) {
        return position.sdPlayer == 0;
    }

    public static boolean isMaid(Position position) {
        return position.sdPlayer == 1;
    }

    /** 60-move natural draw limit. */
    public static boolean reachMoveLimit(Position position) {
        return position.moveNum > 60;
    }

    /** Threefold repetition draw. */
    public static boolean isRepeat(Position position) {
        return position.repStatus(3) > 0;
    }
}
