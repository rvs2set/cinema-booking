import java.time.Instant;

/**
 * Бронь: один или несколько соседних мест в одном ряду, закреплённых за пользователем.
 * <p>
 * Все поля, кроме состояния, неизменяемы. Состояние меняет только {@link Screening}
 * под своей блокировкой; оно объявлено {@code volatile}, поэтому его безопасно читать
 * из любого потока.
 */
public final class Booking {
    private final String id;
    private final int screeningId;
    private final String userId;
    private final int row;
    private final int firstSeat;
    private final int seatCount;
    private final Instant createdAt;
    private final Instant expiresAt;
    private volatile BookingStatus status = BookingStatus.PENDING;

    /**
     * @param id          идентификатор брони
     * @param screeningId номер сеанса
     * @param userId      пользователь
     * @param row         номер ряда (с 1)
     * @param firstSeat   номер первого места (с 1)
     * @param seatCount   количество мест подряд
     * @param createdAt   момент создания
     * @param expiresAt   момент, после которого неоплаченная бронь отменяется
     */
    Booking(String id, int screeningId, String userId, int row, int firstSeat, int seatCount,
            Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.screeningId = screeningId;
        this.userId = userId;
        this.row = row;
        this.firstSeat = firstSeat;
        this.seatCount = seatCount;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /** @return идентификатор брони вида «сеанс-номер» */
    public String getId() {
        return id;
    }

    /** @return номер сеанса */
    public int getScreeningId() {
        return screeningId;
    }

    /** @return пользователь, оформивший бронь */
    public String getUserId() {
        return userId;
    }

    /** @return номер ряда (с 1) */
    public int getRow() {
        return row;
    }

    /** @return номер первого места (с 1) */
    public int getFirstSeat() {
        return firstSeat;
    }

    /** @return номер последнего места (с 1) */
    public int getLastSeat() {
        return firstSeat + seatCount - 1;
    }

    /** @return количество мест */
    public int getSeatCount() {
        return seatCount;
    }

    /** @return момент создания брони */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** @return момент автоматической отмены, если бронь не будет оплачена */
    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** @return текущее состояние брони */
    public BookingStatus getStatus() {
        return status;
    }

    void setStatus(BookingStatus status) {
        this.status = status;
    }
}
