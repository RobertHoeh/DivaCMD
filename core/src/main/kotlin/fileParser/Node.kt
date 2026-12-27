package com.robert.fileParser

import kotlin.collections.iterator

sealed interface Node {
    data class Leaf(val value: String) : Node {
        override fun toString(): String {
            return value
        }
    }
    data class Branch(val children: MutableMap<String, Node> = mutableMapOf()) : Node {
        override fun toString(): String = lines("").joinToString("\n")

        private fun lines(prefix: String): Sequence<String> = sequence {
            for ((key, node) in children) {
                val path = if (prefix.isEmpty()) key else "$prefix.$key"
                when (node) {
                    is Leaf -> yield("$path=${node}")
                    is Branch -> yieldAll(node.lines(path))
                }
            }
        }

        fun put(path: List<String>, value: String) {
            var current = this
            for (key in path.dropLast(1)) {
                current = current.children.getOrPut(key) { Branch() } as? Branch ?:
                        error("($key) already holds a value!")
            }
            current[path.last()] = Leaf(value)
        }

        fun trim(songId: String) =
            Branch(mutableMapOf("pv_$songId" to this["pv_$songId"] as Branch))

        fun trim(songIds: List<String>): Branch {
            val root = Branch()
            for (id in songIds) root.children.putAll(trim(id).children)

            return root
        }

        operator fun get(index: String): Node? =
            children[index]

        operator fun set(index: String, value: Node) {
            children[index] = value
        }
    }
}
