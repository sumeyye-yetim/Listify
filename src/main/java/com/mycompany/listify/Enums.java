
package com.mycompany.listify;

public final class Enums {

    public enum Priority {
        HIGH(1),
        MEDIUM(2),
        LOW(3);

        private final int rank;
        Priority(int rank) { this.rank = rank; }
        public int rank() { return rank; }
    }

    public enum Status {
        TODO,
        DONE
    }

    // Private constructor to prevent instantiation
    private Enums() {}
}
