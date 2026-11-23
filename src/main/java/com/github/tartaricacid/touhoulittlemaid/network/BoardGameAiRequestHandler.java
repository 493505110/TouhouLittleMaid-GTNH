package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.Point;
import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position;
import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Search;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidGomokuAI;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.util.CChessUtil;
import com.github.tartaricacid.touhoulittlemaid.util.WChessUtil;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;

public class BoardGameAiRequestHandler implements IMessageHandler<BoardGameAiRequestMessage, IMessage> {

    @Override
    public IMessage onMessage(BoardGameAiRequestMessage message, MessageContext context) {
        if (!context.side.isClient()) {
            return null;
        }
        CompletableFuture.runAsync(() -> computeMove(message));
        return null;
    }

    private static void computeMove(BoardGameAiRequestMessage request) {
        BoardGameAiResponseMessage response = new BoardGameAiResponseMessage(
            request.game,
            request.x,
            request.y,
            request.z,
            request.position,
            0,
            -1,
            -1,
            Point.EMPTY,
            false,
            false);
        try {
            if (request.game == 0) {
                GomokuCodec.StateData state = GomokuCodec.decode(request.position);
                Point latest = state.latestPoint();
                Point move = MaidGomokuAI.getService(request.gomokuWinCount)
                    .getPoint(state.board(), latest);
                response.pointX = move.x;
                response.pointY = move.y;
                response.pointType = move.type;
                Thread.sleep(
                    ThreadLocalRandom.current()
                        .nextInt(250, 1500));
            } else if (request.game == 1) {
                long started = System.currentTimeMillis();
                Position position = new Position();
                position.fromFen(request.position);
                response.maidLost = CChessUtil.isMaid(position) && position.isMate();
                if (!response.maidLost) {
                    response.move = new Search(position, 12).searchMain(1000);
                    Position afterMove = new Position();
                    afterMove.fromFen(request.position);
                    response.playerLost = response.move != 0 && afterMove.makeMove(response.move)
                        && CChessUtil.isPlayer(afterMove)
                        && afterMove.isMate();
                }
                Thread.sleep(Math.max(0L, 1000L - (System.currentTimeMillis() - started)));
            } else if (request.game == 2) {
                long started = System.currentTimeMillis();
                com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position position = new com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position();
                position.fromFen(request.position);
                response.maidLost = WChessUtil.isMaid(position) && position.isMate();
                if (!response.maidLost) {
                    response.move = new com.github.tartaricacid.touhoulittlemaid.api.game.chess.Search(position, 12)
                        .searchMain(1000);
                    com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position afterMove = new com.github.tartaricacid.touhoulittlemaid.api.game.chess.Position();
                    afterMove.fromFen(request.position);
                    response.playerLost = response.move != 0 && afterMove.makeMove(response.move)
                        && WChessUtil.isPlayer(afterMove)
                        && afterMove.isMate();
                }
                Thread.sleep(Math.max(0L, 1000L - (System.currentTimeMillis() - started)));
            } else {
                return;
            }
            CommonProxy.NETWORK.sendToServer(response);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {
            // Invalid saved board state does not produce an AI response.
        }
    }
}
