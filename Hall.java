/**
 * Схема зрительного зала: ряды и места с их состоянием.
 * <p>
 * Ряды и места нумеруются с 1. Класс <b>не потокобезопасен</b>: им владеет
 * {@link Screening}, который обращается к залу только под своей блокировкой.
 * Класс ничего не выводит на экран.
 */
public class Hall {
    private final int rows;
    private final int seatsPerRow;
    private final SeatStatus[][] seats;

    /**
     * @param rows        число рядов (1..100)
     * @param seatsPerRow число мест в ряду (1..100)
     * @throws IllegalArgumentException если размеры вне допустимых границ
     */
    public Hall(int rows, int seatsPerRow) {
        if (rows < 1 || rows > 100 || seatsPerRow < 1 || seatsPerRow > 100) {
            throw new IllegalArgumentException("Размер зала: от 1 до 100 рядов и от 1 до 100 мест в ряду");
        }
        this.rows = rows;
        this.seatsPerRow = seatsPerRow;
        this.seats = new SeatStatus[rows][seatsPerRow];
        for (SeatStatus[] row : seats) {
            java.util.Arrays.fill(row, SeatStatus.FREE);
        }
    }

    /** @return число рядов */
    public int getRows() {
        return rows;
    }

    /** @return число мест в ряду */
    public int getSeatsPerRow() {
        return seatsPerRow;
    }

    /** @return общее число мест */
    public int getCapacity() {
        return rows * seatsPerRow;
    }

    /**
     * Проверяет, что блок из {@code count} соседних мест целиком лежит в зале.
     *
     * @param row       номер ряда
     * @param firstSeat номер первого места
     * @param count     число мест
     * @return {@code true}, если блок помещается в зал
     */
    public boolean isInside(int row, int firstSeat, int count) {
        return row >= 1 && row <= rows && firstSeat >= 1 && count >= 1
                && firstSeat <= seatsPerRow && count <= seatsPerRow - firstSeat + 1;
    }

    /**
     * @param row       номер ряда
     * @param firstSeat номер первого места
     * @param count     число мест
     * @return {@code true}, если все места блока свободны (блок должен лежать в зале)
     */
    public boolean isFree(int row, int firstSeat, int count) {
        for (int i = 0; i < count; i++) {
            if (seats[row - 1][firstSeat - 1 + i] != SeatStatus.FREE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Устанавливает состояние всех мест блока.
     *
     * @param row       номер ряда
     * @param firstSeat номер первого места
     * @param count     число мест
     * @param status    новое состояние
     */
    public void set(int row, int firstSeat, int count, SeatStatus status) {
        for (int i = 0; i < count; i++) {
            seats[row - 1][firstSeat - 1 + i] = status;
        }
    }

    /**
     * @param row  номер ряда
     * @param seat номер места
     * @return состояние места
     */
    public SeatStatus get(int row, int seat) {
        return seats[row - 1][seat - 1];
    }

    /**
     * Ищет первый (по рядам, затем по местам) блок из {@code count} свободных соседних мест.
     *
     * @param count нужное число мест
     * @return массив {ряд, первое место} или {@code null}, если такого блока нет
     */
    public int[] findAdjacentFree(int count) {
        if (count < 1 || count > seatsPerRow) {
            return null;
        }
        for (int row = 1; row <= rows; row++) {
            int run = 0;
            for (int seat = 1; seat <= seatsPerRow; seat++) {
                run = seats[row - 1][seat - 1] == SeatStatus.FREE ? run + 1 : 0;
                if (run == count) {
                    return new int[]{row, seat - count + 1};
                }
            }
        }
        return null;
    }

    /**
     * @param status состояние
     * @return сколько мест находится в этом состоянии
     */
    public int count(SeatStatus status) {
        int result = 0;
        for (SeatStatus[] row : seats) {
            for (SeatStatus seat : row) {
                if (seat == status) result++;
            }
        }
        return result;
    }

    /** @return копия схемы зала: {@code [ряд - 1][место - 1]} */
    public SeatStatus[][] copyOfSeats() {
        SeatStatus[][] copy = new SeatStatus[rows][];
        for (int i = 0; i < rows; i++) {
            copy[i] = seats[i].clone();
        }
        return copy;
    }
}
