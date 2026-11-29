package com.bizkit.adt.stack;

// A stack made of linked nodes. The top of the stack is the first node in the
// chain, so push, pop and peek are all O(1) and the stack never has to resize.
public final class LinkedStack<T> implements StackInterface<T> {

    private Node<T> topNode;
    private int numberOfEntries;

    public LinkedStack() {
        topNode = null;
        numberOfEntries = 0;
    }

    @Override
    public void push(T newEntry) {
        if (newEntry == null) {
            throw new IllegalArgumentException("Cannot push null onto the stack.");
        }
        // The new node points at the old top, so it becomes the new first node.
        topNode = new Node<>(newEntry, topNode);
        numberOfEntries++;
    }

    @Override
    public T pop() {
        // peek does the empty check for us, so pop throws the same exception.
        T top = peek();
        Node<T> oldTop = topNode;
        topNode = oldTop.next;
        // Unlink the old node so it doesn't keep the popped entry from being garbage collected.
        oldTop.next = null;
        oldTop.data = null;
        numberOfEntries--;
        return top;
    }

    @Override
    public T peek() {
        if (isEmpty()) {
            throw new StackUnderflowException("Cannot read from an empty stack.");
        }
        return topNode.data;
    }

    @Override
    public boolean isEmpty() {
        return topNode == null;
    }

    // We keep a count instead of walking the chain, so size is O(1) too.
    @Override
    public int size() {
        return numberOfEntries;
    }

    // Dropping the top node is enough. Nothing else points at the rest of the chain.
    @Override
    public void clear() {
        topNode = null;
        numberOfEntries = 0;
    }

    // Shows the entries from the top down, for example [top -> carbonara -> parm].
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("[top");
        Node<T> current = topNode;
        while (current != null) {
            text.append(" -> ").append(current.data);
            current = current.next;
        }
        return text.append(']').toString();
    }

    // One link in the chain: the entry, and the node underneath it.
    private static final class Node<E> {
        private E data;
        private Node<E> next;

        private Node(E data, Node<E> next) {
            this.data = data;
            this.next = next;
        }
    }
}
