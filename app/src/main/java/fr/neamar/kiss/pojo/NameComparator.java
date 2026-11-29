package fr.neamar.kiss.pojo;

import java.util.Comparator;

/**
 * Comparator for comparing {@link Pojo} by name.
 */
public class NameComparator implements Comparator<Pojo> {
    @Override
    public int compare(Pojo lhs, Pojo rhs) {
        return lhs.compareTo(rhs);
    }
}
