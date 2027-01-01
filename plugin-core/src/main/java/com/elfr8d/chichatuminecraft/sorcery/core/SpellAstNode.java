package com.elfr8d.chichatuminecraft.sorcery.core;

import java.util.List;

/**
 * Nodos del AST compilado del Lenguaje Rúnico (SPEC_SORCERY §3.2).
 * Cero dependencias de Bukkit/Paper.
 */
public sealed interface SpellAstNode permits
    SpellAstNode.SimpleNode,
    SpellAstNode.IfNode,
    SpellAstNode.RepeatNode,
    SpellAstNode.ForEachNode,
    SpellAstNode.OnHitNode {

    int slotIndex();
    RuneInstruction instruction();

    record SimpleNode(int slotIndex, RuneInstruction instruction) implements SpellAstNode {}

    record IfNode(
        int slotIndex,
        RuneInstruction instruction,
        RuneCondition condition,
        List<SpellAstNode> thenBranch,
        List<SpellAstNode> elseBranch
    ) implements SpellAstNode {
        public IfNode {
            thenBranch = List.copyOf(thenBranch);
            elseBranch = List.copyOf(elseBranch);
        }
    }

    record RepeatNode(
        int slotIndex,
        RuneInstruction instruction,
        int count,
        List<SpellAstNode> body
    ) implements SpellAstNode {
        public RepeatNode {
            body = List.copyOf(body);
        }
    }

    record ForEachNode(
        int slotIndex,
        RuneInstruction instruction,
        int maxEntities,
        List<SpellAstNode> body
    ) implements SpellAstNode {
        public ForEachNode {
            body = List.copyOf(body);
        }
    }

    record OnHitNode(
        int slotIndex,
        RuneInstruction instruction,
        List<SpellAstNode> body
    ) implements SpellAstNode {
        public OnHitNode {
            body = List.copyOf(body);
        }
    }
}
