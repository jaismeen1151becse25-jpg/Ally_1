package ally;

import java.util.List;
import java.util.stream.Collectors;

public class Utils {

    public static double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }

    public static <T extends Models.Entity> List<T> newestFirst(List<T> list) {
        return list.stream()
                .sorted((a, b) -> Long.compare(b.id, a.id))
                .collect(Collectors.toList());
    }

    public static double total(List<? extends Number> numbers) {
        double sum = 0;
        for (Number n : numbers) {
            sum += n.doubleValue();
        }
        return sum;
    }

    public static <T> List<T> lastN(List<T> list, int n) {
        return list.stream()
                .skip(Math.max(0, list.size() - n))
                .collect(Collectors.toList());
    }

    public static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }
}
