package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.session.save.Autosave;
import com.kniazkov.war.session.save.GameFiles;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/** Один каталог продолжения на открытый профиль. У каждой партии один действующий получатель записей. */
public final class SavedGames {
    private final GameFiles files;
    private final String version;
    private final Clock clock;
    private final StrengthAssessment assessment;
    private final Map<Long, Object> owners = new HashMap<>();

    /**
     * Создаёт каталог партий приложения.
     * @param files открытые файлы профиля
     * @param version версия приложения из манифеста
     * @param clock часы для отметок времени сохранения
     */
    public SavedGames(GameFiles files, String version, Clock clock) {
        this(files, version, clock, StrengthAssessment.NONE);
    }

    /**
     * Подключает оценщик начала раунда для открываемых сеансов.
     * @param files файлы профиля
     * @param version версия приложения
     * @param clock часы сохранений
     * @param assessment внешний анализатор
     */
    public SavedGames(GameFiles files, String version, Clock clock, StrengthAssessment assessment) {
        this.assessment = Objects.requireNonNull(assessment, "assessment");
        this.files = Objects.requireNonNull(files, "files");
        this.version = Objects.requireNonNull(version, "version");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Записывает карту и первую позицию принятой партии. При сбое можно передать ту же партию повторно.
     * @param initial исходная партия до исполнения следующего действия
     * @return постоянный номер после успешной записи обоих файлов
     * @throws IOException если запись не удалась
     */
    public synchronized long create(GameState initial) throws IOException {
        if (initial.turn().phase() == TurnPhase.CLOSED) {
            throw new IllegalArgumentException("Нельзя начать закрытую партию");
        }
        long number = files.nextNumber();
        var data = MapData.from(initial.world());
        byte[] map = BinaryFile.MAP.encode(number, data.rules(), version, 1, out -> MapCodec.write(out, data));
        var codec = new PositionCodec(number, data, BinaryFile.stamp(map));
        var header = PositionHeader.of(1, clock.instant(), codec.stamp(), data.map().size(), initial.snapshot());
        files.create(number, map, codec.encode(header, version, initial.snapshot()));
        return number;
    }

    /**
     * Проверяет оба файла, восстанавливает игру и подключает запись к очереди команд.
     * Повторное открытие отменяет право прежнего сеанса записывать эту партию.
     * @param number номер в списке партий
     * @param failure обработчик сбоя последующего автосохранения
     * @return новый сеанс с собственной версией позиции и прежними счётчиками игры
     * @throws UnsupportedSaveException если формат или правила неизвестны
     * @throws IOException если партия закрыта, недоступна или повреждена
     */
    public synchronized CommandQueue open(long number, Consumer<SaveFailure> failure) throws IOException {
        Objects.requireNonNull(failure, "failure");
        byte[] position = files.readPosition(number, BinaryFile.POSITION.limit());
        return BinaryFile.POSITION.decode(number, position, (in, rules, application, format) -> {
            var header = PositionHeader.read(in, format);
            if (header.turn().phase() == TurnPhase.CLOSED) {
                throw new IOException("Партия завершена");
            }
            byte[] map = files.readMap(number, BinaryFile.MAP.limit());
            var codec = PositionCodec.load(number, map, rules, header);
            var game = codec.restore(in, header, format);
            var writer = new Writer(codec, header.sequence());
            var queue = new CommandQueue(game, writer, failure, assessment);
            owners.put(number, writer.token);
            return queue;
        });
    }

    /**
     * Читает заголовки и проверяет целостность файлов без выполнения игровых действий.
     * @return сначала недавние партии, затем недоступные, завершённые пропущены
     * @throws IOException если сам каталог недоступен
     */
    public synchronized List<SaveEntry> list() throws IOException {
        var entries = new ArrayList<SaveEntry>();
        for (long number : files.numbers()) {
            entry(number).ifPresent(entries::add);
        }
        entries.sort(Comparator.comparing(SavedGames::date).thenComparingLong(SaveEntry::number).reversed());
        return List.copyOf(entries);
    }

    /**
     * Удаляет выбранную запись, включая повреждённую или несовместимую. При изменении строки
     * после показа списка требуется повторный выбор. Прежний сеанс теряет право записи.
     * @param selected сведения из подтверждения удаления
     * @throws IOException если запись изменилась или файлы не удалось удалить
     */
    public synchronized void delete(SaveEntry selected) throws IOException {
        long number = selected.number();
        if (entry(number).filter(selected::equals).isEmpty()) {
            throw new IOException("Запись партии изменилась " + number);
        }
        files.delete(number);
        owners.remove(number);
    }

    private static Instant date(SaveEntry entry) {
        return entry.details().map(SaveEntry.Details::saved).orElse(Instant.MIN);
    }

    private Optional<SaveEntry> entry(long number) {
        try {
            byte[] position = files.readPosition(number, BinaryFile.POSITION.limit());
            return BinaryFile.POSITION.decode(number, position, (in, rules, application, format) -> {
                var header = PositionHeader.read(in, format);
                if (header.turn().phase() == TurnPhase.CLOSED) {
                    return Optional.empty();
                }
                byte[] map = files.readMap(number, BinaryFile.MAP.limit());
                PositionCodec.checkMap(number, map, rules, header);
                return Optional.of(new SaveEntry(number, SaveEntry.Status.READY, Optional.of(application),
                        Optional.of(header.details())));
            });
        } catch (UnsupportedSaveException unsupported) {
            return Optional.of(new SaveEntry(number, SaveEntry.Status.UNSUPPORTED,
                    Optional.of(unsupported.application()), Optional.empty()));
        } catch (IOException damaged) {
            return Optional.of(new SaveEntry(number, SaveEntry.Status.DAMAGED, Optional.empty(), Optional.empty()));
        }
    }

    /** Счётчик растёт после подтверждённой замены. В каталоге хранится только маркер права записи. */
    private final class Writer implements Autosave {
        private final Object token = new Object();
        private final PositionCodec codec;
        private long sequence;

        private Writer(PositionCodec codec, long sequence) {
            this.codec = codec;
            this.sequence = sequence;
        }

        @Override
        public void save(GameSnapshot snapshot) throws IOException {
            synchronized (SavedGames.this) {
                long number = codec.number();
                if (owners.get(number) != token || sequence == Long.MAX_VALUE) {
                    throw new IOException("Запись этой партии из данного сеанса невозможна");
                }
                var header = PositionHeader.of(sequence + 1, clock.instant(), codec.stamp(),
                        codec.data().map().size(), snapshot);
                files.update(number, codec.encode(header, version, snapshot));
                sequence = header.sequence();
                if (snapshot.turn().phase() == TurnPhase.CLOSED) {
                    owners.remove(number);
                }
            }
        }
    }
}
