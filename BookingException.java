/**
 * Ожидаемая ошибка бронирования: неверный запрос, занятые места, истёкшая бронь и т.п.
 * Сообщение предназначено для показа пользователю.
 */
public class BookingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final FailureReason reason;

    /**
     * @param reason  причина отказа
     * @param message понятное пользователю описание
     */
    public BookingException(FailureReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** @return причина отказа */
    public FailureReason getReason() {
        return reason;
    }
}
