package example.demo;

import com.scaffold.auth.annotation.RequirePermission;
import com.scaffold.common.api.PageQuery;
import com.scaffold.common.api.PageResult;
import com.scaffold.common.api.Result;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/api/demo/records")
public class RecordController {
    private static final List<Item> ITEMS = IntStream.rangeClosed(1, 23)
            .mapToObj(i -> new Item(Long.toString(9007199254740992L + i), "Record " + i))
            .toList();

    @GetMapping
    @RequirePermission("demo:record:list")
    public Result<PageResult<Item>> list(
            @RequestParam(name = "page", defaultValue = "1") long page,
            @RequestParam(name = "size", defaultValue = "10") long size) {
        PageQuery query = new PageQuery();
        query.setPage(page);
        query.setSize(size);
        if (page < 1 || size < 1 || size > 100) {
            throw new BizException(ResultCode.PARAM_INVALID, "page 必须大于 0，size 必须为 1–100");
        }
        // Check before multiplying to avoid overflow for very large page numbers.
        long lastPage = (ITEMS.size() + size - 1) / size;
        int from = page > lastPage ? ITEMS.size() : (int) query.getOffset();
        int to = (int) Math.min(from + size, ITEMS.size());
        return Result.success(new PageResult<>(ITEMS.size(), page, size, ITEMS.subList(from, to)));
    }

    public record Item(String id, String name) {}
}
