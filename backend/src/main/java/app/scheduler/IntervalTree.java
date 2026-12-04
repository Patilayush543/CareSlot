package app.scheduler;

import java.util.ArrayList;
import java.util.List;

/** A treap-backed interval search tree for half-open time ranges [start, end). */
public final class IntervalTree {
    public static final class NodeView {
        public final int low;
        public final int high;
        public final int maxEnd;
        public final String type;
        public final String patientName;
        public final NodeView left;
        public final NodeView right;

        NodeView(Node node) {
            low = node.value.startMinute;
            high = node.value.getIntervalEnd();
            maxEnd = node.maxEnd;
            type = node.value.type;
            patientName = node.value.patientName;
            left = node.left == null ? null : new NodeView(node.left);
            right = node.right == null ? null : new NodeView(node.right);
        }
    }

    private static final class Node {
        Appointment value;
        int maxEnd;
        int priority;
        Node left;
        Node right;

        Node(Appointment value) {
            this.value = value;
            maxEnd = value.getIntervalEnd();
            priority = value.id.hashCode();
        }
    }

    private Node root;
    private int size;

    public int size() { return size; }

    public Appointment findOverlap(int start, int end) {
        validateRange(start, end);
        Node match = find(root, start, end);
        return match == null ? null : match.value;
    }

    public Appointment findOverlapExcept(int start, int end, String excludedId) {
        validateRange(start, end);
        Node match = findExcept(root, start, end, excludedId);
        return match == null ? null : match.value;
    }

    public List<Appointment> findOverlaps(int start, int end) {
        validateRange(start, end);
        List<Appointment> matches = new ArrayList<Appointment>();
        collectOverlaps(root, start, end, matches);
        return matches;
    }

    public List<Appointment> all() {
        List<Appointment> result = new ArrayList<Appointment>();
        collect(root, result);
        return result;
    }

    public NodeView snapshot() { return root == null ? null : new NodeView(root); }

    public void insert(Appointment appointment) {
        if (appointment == null) throw new IllegalArgumentException("Appointment is required.");
        if (findOverlap(appointment.startMinute, appointment.getIntervalEnd()) != null)
            throw new IllegalArgumentException("That time overlaps an existing appointment.");
        root = insertNode(root, new Node(appointment));
        size++;
    }

    public boolean remove(Appointment appointment) {
        if (appointment == null) throw new IllegalArgumentException("Appointment is required.");
        if (findByKey(root, appointment) == null) return false;
        root = removeNode(root, appointment);
        size--;
        return true;
    }

    private void validateRange(int start, int end) {
        if (start < 0 || end > 24 * 60 || start >= end)
            throw new IllegalArgumentException("Time range must be valid and end after start.");
    }

    private Node find(Node node, int start, int end) {
        if (node == null) return null;
        if (start < node.value.getIntervalEnd() && node.value.startMinute < end) return node;
        if (node.left != null && node.left.maxEnd > start) {
            Node match = find(node.left, start, end);
            if (match != null) return match;
        }
        return node.value.startMinute >= end ? null : find(node.right, start, end);
    }

    private Node findExcept(Node node, int start, int end, String excludedId) {
        if (node == null || node.maxEnd <= start) return null;
        Node match = findExcept(node.left, start, end, excludedId);
        if (match != null) return match;
        if (!node.value.id.equals(excludedId) && node.value.startMinute < end
                && node.value.getIntervalEnd() > start) return node;
        return node.value.startMinute >= end ? null : findExcept(node.right, start, end, excludedId);
    }

    private void collectOverlaps(Node node, int start, int end, List<Appointment> matches) {
        if (node == null || node.maxEnd <= start) return;
        collectOverlaps(node.left, start, end, matches);
        if (node.value.startMinute < end && node.value.getIntervalEnd() > start) matches.add(node.value);
        if (node.value.startMinute < end) collectOverlaps(node.right, start, end, matches);
    }

    private void collect(Node node, List<Appointment> result) {
        if (node == null) return;
        collect(node.left, result);
        result.add(node.value);
        collect(node.right, result);
    }

    private Node findByKey(Node node, Appointment appointment) {
        if (node == null) return null;
        int comparison = compare(appointment, node.value);
        if (comparison == 0) return node;
        return comparison < 0 ? findByKey(node.left, appointment) : findByKey(node.right, appointment);
    }

    private Node removeNode(Node node, Appointment appointment) {
        int comparison = compare(appointment, node.value);
        if (comparison < 0) {
            node.left = removeNode(node.left, appointment);
            refresh(node);
            return node;
        }
        if (comparison > 0) {
            node.right = removeNode(node.right, appointment);
            refresh(node);
            return node;
        }
        return merge(node.left, node.right);
    }

    private Node merge(Node left, Node right) {
        if (left == null) return right;
        if (right == null) return left;
        if (left.priority < right.priority) {
            left.right = merge(left.right, right);
            refresh(left);
            return left;
        }
        right.left = merge(left, right.left);
        refresh(right);
        return right;
    }

    private Node insertNode(Node node, Node added) {
        if (node == null) return added;
        if (compare(added.value, node.value) < 0) {
            node.left = insertNode(node.left, added);
            if (node.left.priority < node.priority) node = rotateRight(node);
        } else {
            node.right = insertNode(node.right, added);
            if (node.right.priority < node.priority) node = rotateLeft(node);
        }
        refresh(node);
        return node;
    }

    private int compare(Appointment a, Appointment b) {
        int time = Integer.compare(a.startMinute, b.startMinute);
        return time != 0 ? time : a.id.compareTo(b.id);
    }

    private Node rotateRight(Node top) {
        Node next = top.left;
        top.left = next.right;
        next.right = top;
        refresh(top);
        refresh(next);
        return next;
    }

    private Node rotateLeft(Node top) {
        Node next = top.right;
        top.right = next.left;
        next.left = top;
        refresh(top);
        refresh(next);
        return next;
    }

    private void refresh(Node node) {
        node.maxEnd = node.value.getIntervalEnd();
        if (node.left != null) node.maxEnd = Math.max(node.maxEnd, node.left.maxEnd);
        if (node.right != null) node.maxEnd = Math.max(node.maxEnd, node.right.maxEnd);
    }
}
