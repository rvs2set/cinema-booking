import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Потокобезопасный сборщик статистики бронирований.
 * <p>
 * Все методы синхронизированы, поэтому снимок {@link #snapshot()} всегда согласован:
 * счётчики в нём относятся к одному моменту времени.
 * <ul>
 *   <li><b>Попытка бронирования</b> заканчивается либо удержанием мест ({@code reservations}),
 *       либо отказом ({@code rejected}, с причиной).</li>
 *   <li><b>Удержанная бронь</b> затем оплачивается ({@code confirmed}), отменяется
 *       пользователем ({@code cancelled}) или истекает ({@code expired}).</li>
 * </ul>
 */
public class BookingStatistics {
    private long reservations;
    private long confirmed;
    private long ticketsSold;
    private long cancelled;
    private long expired;
    private final Map<FailureReason, Long> rejected = new EnumMap<>(FailureReason.class);

    /** Фиксирует успешное удержание мест. */
    public synchronized void recordReservation() {
        reservations++;
    }

    /**
     * Фиксирует отказ в попытке бронирования.
     *
     * @param reason причина отказа
     */
    public synchronized void recordRejected(FailureReason reason) {
        Long current = rejected.get(reason);
        rejected.put(reason, current == null ? 1L : current + 1);
    }

    /**
     * Фиксирует оплату брони.
     *
     * @param seats число проданных билетов
     */
    public synchronized void recordConfirmed(int seats) {
        confirmed++;
        ticketsSold += seats;
    }

    /** Фиксирует отмену брони пользователем. */
    public synchronized void recordCancelled() {
        cancelled++;
    }

    /** Фиксирует автоматическую отмену неоплаченной брони. */
    public synchronized void recordExpired() {
        expired++;
    }

    /** @return согласованный снимок текущих значений */
    public synchronized Snapshot snapshot() {
        return new Snapshot(reservations, confirmed, ticketsSold, cancelled, expired, new EnumMap<>(rejected));
    }

    /** Неизменяемый снимок статистики. */
    public static final class Snapshot {
        private final long reservations;
        private final long confirmed;
        private final long ticketsSold;
        private final long cancelled;
        private final long expired;
        private final Map<FailureReason, Long> rejected;

        Snapshot(long reservations, long confirmed, long ticketsSold, long cancelled, long expired,
                 Map<FailureReason, Long> rejected) {
            this.reservations = reservations;
            this.confirmed = confirmed;
            this.ticketsSold = ticketsSold;
            this.cancelled = cancelled;
            this.expired = expired;
            this.rejected = Collections.unmodifiableMap(rejected);
        }

        /** @return сколько раз места были успешно удержаны */
        public long getReservations() {
            return reservations;
        }

        /** @return число оплаченных броней */
        public long getConfirmed() {
            return confirmed;
        }

        /** @return число проданных билетов (мест) */
        public long getTicketsSold() {
            return ticketsSold;
        }

        /** @return число броней, отменённых пользователем */
        public long getCancelled() {
            return cancelled;
        }

        /** @return число броней, автоматически отменённых по истечении времени */
        public long getExpired() {
            return expired;
        }

        /** @return отказы по причинам (только причины, которые встречались) */
        public Map<FailureReason, Long> getRejectedByReason() {
            return rejected;
        }

        /** @return общее число отказов в бронировании */
        public long getRejected() {
            long total = 0;
            for (long value : rejected.values()) total += value;
            return total;
        }

        /** @return общее число попыток бронирования */
        public long getAttempts() {
            return reservations + getRejected();
        }

        /** @return успешные бронирования: оплаченные брони */
        public long getSuccessful() {
            return confirmed;
        }

        /** @return неуспешные бронирования: отказы, отмены пользователем и истёкшие брони */
        public long getUnsuccessful() {
            return getRejected() + cancelled + expired;
        }

        /** @return доля оплаченных броней среди удержанных (0..1), 0 если удержаний не было */
        public double getConversionRate() {
            return reservations == 0 ? 0.0 : (double) confirmed / reservations;
        }
    }
}
