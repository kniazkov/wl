package com.kniazkov.war.generation.balance;

import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import java.util.List;

/** Одна исходная карта, независимо от числа вариантов производства и перестановок цветов. */
sealed interface Attempt {
    int number();

    record Accepted(int number, List<Candidate> candidates) implements Attempt {
        public Accepted {
            candidates = List.copyOf(candidates);
        }
    }

    record Rejected(int number, Failure reason) implements Attempt {
    }
}
