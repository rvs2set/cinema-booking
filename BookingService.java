import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentNavigableMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Система бронирования билетов: набор сеансов, общая статистика и фоновая автоотмена
 * неоплаченных броней.
 * <p>
 * Методы можно вызывать одновременно из многих потоков. Фоновый поток-демон с заданным
 * периодом отменяет брони, которые не были оплачены за время удержания
 * ({@link #BookingService(Clock, Duration, Duration)}). После использования сервис нужно
 * закрыть ({@link #close()}).
 * <p>
 * Идентификатор брони имеет вид {@code <номер сеанса>-<номер>}, например {@code 1-7}.
 * Класс ничего не выводит на экран.
 */
public class BookingService implements AutoCloseable {
    private final Clock clock;
    private final Duration holdDuration;
    private final BookingStatistics statistics = new BookingStatistics();
    private final ConcurrentNavigableMap<Integer, Screening> screenings = new ConcurrentSkipListMap<>();
    private final AtomicInteger nextScreeningId = new AtomicInteger(1);
    private final ScheduledExecutorService scheduler;

    /**
     * @param clock        источник времени
     * @param holdDuration сколько времени места удерживаются до оплаты (больше нуля)
     * @param sweepPeriod  как часто проверять и отменять просроченные брони (больше нуля)
     * @throws IllegalArgumentException если длительности не положительны
     */
    public BookingService(Clock clock, Duration holdDuration, Duration sweepPeriod) {
        if (holdDuration.isZero() || holdDuration.isNegative() || sweepPeriod.isZero() || sweepPeriod.isNegative()) {
            throw new IllegalArgumentException("Время удержания и период проверки должны быть положительными");
        }
        this.clock = clock;
        this.holdDuration = holdDuration;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "booking-expiry");
                thread.setDaemon(true);
                return thread;
            }
        });
        long period = Math.max(1, sweepPeriod.toMillis());
        scheduler.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                sweep();
            }
        }, period, period, TimeUnit.MILLISECONDS);
    }

    /**
     * Добавляет сеанс.
     *
     * @param movie       название фильма
     * @param rows        число рядов (1..100)
     * @param seatsPerRow число мест в ряду (1..100)
     * @return номер нового сеанса
     * @throws IllegalArgumentException если размеры зала недопустимы
     */
    public int addScreening(String movie, int rows, int seatsPerRow) {
        Hall hall = new Hall(rows, seatsPerRow);
        int id = nextScreeningId.getAndIncrement();
        screenings.put(id, new Screening(id, movie, hall, clock, holdDuration, statistics));
        return id;
    }

    /** @return все сеансы по возрастанию номера */
    public List<Screening> getScreenings() {
        return new ArrayList<>(screenings.values());
    }

    /**
     * @param screeningId номер сеанса
     * @return сеанс
     * @throws BookingException если сеанса нет
     */
    public Screening getScreening(int screeningId) {
        Screening screening = screenings.get(screeningId);
        if (screening == null) {
            statistics.recordRejected(FailureReason.UNKNOWN_SCREENING);
            throw new BookingException(FailureReason.UNKNOWN_SCREENING, "Сеанс не найден: " + screeningId);
        }
        return screening;
    }

    /**
     * Удерживает {@code count} соседних мест в ряду.
     *
     * @param screeningId номер сеанса
     * @param userId      имя пользователя
     * @param row         номер ряда (с 1)
     * @param firstSeat   номер первого места (с 1)
     * @param count       число мест
     * @return бронь, ожидающая оплаты
     * @throws BookingException если запрос некорректен или места заняты
     */
    public Booking reserve(int screeningId, String userId, int row, int firstSeat, int count) {
        return getScreening(screeningId).reserve(userId, row, firstSeat, count);
    }

    /**
     * Удерживает первые найденные свободные соседние места.
     *
     * @param screeningId номер сеанса
     * @param userId      имя пользователя
     * @param count       число мест
     * @return бронь, ожидающая оплаты
     * @throws BookingException если запрос некорректен или подходящих мест нет
     */
    public Booking reserveAdjacent(int screeningId, String userId, int count) {
        return getScreening(screeningId).reserveAdjacent(userId, count);
    }

    /**
     * Подтверждает оплату брони.
     *
     * @param bookingId идентификатор брони
     * @return оплаченная бронь
     * @throws BookingException если брони нет, она истекла, отменена или уже оплачена
     */
    public Booking confirm(String bookingId) {
        return screeningOf(bookingId).confirm(bookingId);
    }

    /**
     * Отменяет неоплаченную бронь.
     *
     * @param bookingId идентификатор брони
     * @return отменённая бронь
     * @throws BookingException если брони нет, она истекла, оплачена или уже отменена
     */
    public Booking cancel(String bookingId) {
        return screeningOf(bookingId).cancel(bookingId);
    }

    /**
     * @param bookingId идентификатор брони
     * @return бронь
     * @throws BookingException если такой брони нет
     */
    public Booking getBooking(String bookingId) {
        return screeningOf(bookingId).getBooking(bookingId);
    }

    /** @return согласованный снимок статистики */
    public BookingStatistics.Snapshot getStatistics() {
        return statistics.snapshot();
    }

    /**
     * Отменяет просроченные брони во всех сеансах (то же делает фоновый поток по таймеру).
     *
     * @return сколько броней отменено
     */
    public int sweep() {
        int total = 0;
        for (Screening screening : screenings.values()) {
            try {
                total += screening.expireOverdue();
            } catch (RuntimeException e) {
                // фоновая проверка не должна останавливаться из-за сбоя в одном сеансе
            }
        }
        return total;
    }

    /**
     * Проверяет согласованность всех сеансов и статистики. Корректно работает, когда
     * параллельные операции завершены (иначе статистика и схема могут быть сняты в разные моменты).
     *
     * @return список проблем; пустой, если двойных продаж и расхождений нет
     */
    public List<String> checkConsistency() {
        List<String> problems = new ArrayList<>();
        long sold = 0;
        for (Screening screening : screenings.values()) {
            problems.addAll(screening.checkConsistency());
            sold += screening.countSeats(SeatStatus.SOLD);
        }
        long soldByStatistics = statistics.snapshot().getTicketsSold();
        if (sold != soldByStatistics) {
            problems.add("Проданных мест в залах " + sold + ", а в статистике " + soldByStatistics);
        }
        return problems;
    }

    /** Останавливает фоновую автоотмену. */
    @Override
    public void close() {
        scheduler.shutdownNow();
    }

    private Screening screeningOf(String bookingId) {
        int dash = bookingId == null ? -1 : bookingId.indexOf('-');
        if (dash > 0) {
            try {
                Screening screening = screenings.get(Integer.parseInt(bookingId.substring(0, dash)));
                if (screening != null) {
                    return screening;
                }
            } catch (NumberFormatException ignored) {
                // неверный формат — ниже будет сообщение «бронь не найдена»
            }
        }
        throw new BookingException(FailureReason.UNKNOWN_BOOKING, "Бронь не найдена: " + bookingId);
    }
}
