package io.mango.infra.persistence.api.datasource;

import com.alibaba.ttl.TransmittableThreadLocal;

import org.springframework.util.StringUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 当前线程数据源上下文。
 */
public final class PersistenceDataSourceContext {

    /** 路由数据源在事务内回读已绑定的库名：事务开始后连接就定了，语句不能再换库。 */
    private static volatile Supplier<Optional<String>> transactionBoundDataSourceLookup = Optional::empty;

    private static final TransmittableThreadLocal<Deque<Entry>> CONTEXT = new TransmittableThreadLocal<>() {
        @Override
        protected Deque<Entry> initialValue() {
            return new ArrayDeque<>();
        }

        /** 跨线程快照必须复制栈：共享同一个 Deque 会让子线程看到主线程 pop 之后的状态。 */
        @Override
        public Deque<Entry> copy(Deque<Entry> parentValue) {
            return new ArrayDeque<>(parentValue);
        }
    };

    private PersistenceDataSourceContext() {
    }

    /** 显式注解声明的数据源，优先级最高。 */
    public static Optional<String> explicit() {
        for (Entry entry : CONTEXT.get()) {
            if (entry.origin() == Origin.EXPLICIT) {
                return Optional.of(entry.name());
            }
        }
        return Optional.empty();
    }

    /** 当前生效的数据源：显式注解优先，其次是模块包声明的归属库。 */
    public static Optional<String> current() {
        Deque<Entry> stack = CONTEXT.get();
        return stack.isEmpty() ? Optional.empty() : Optional.of(stack.peek().name());
    }

    public static Scope use(String dataSourceName) {
        return push(dataSourceName, Origin.EXPLICIT);
    }

    /** 由模块包映射推出的归属库：只用于选事务管理器，不参与 mapper 归属判断。 */
    public static Scope useModule(String dataSourceName) {
        return push(dataSourceName, Origin.MODULE);
    }

    private static Scope push(String dataSourceName, Origin origin) {
        if (!StringUtils.hasText(dataSourceName)) {
            throw new IllegalArgumentException("Datasource name must not be blank");
        }
        Entry entry = new Entry(dataSourceName.trim(), origin);
        CONTEXT.get().push(entry);
        return new Scope(entry);
    }

    public static void registerTransactionBoundDataSourceLookup(Supplier<Optional<String>> lookup) {
        transactionBoundDataSourceLookup = lookup == null ? Optional::empty : lookup;
    }

    public static Optional<String> transactionBoundDataSourceName() {
        return transactionBoundDataSourceLookup.get();
    }

    public static void clear() {
        CONTEXT.remove();
    }

    public static final class Scope implements AutoCloseable {

        private final Entry entry;

        private boolean closed;

        private Scope(Entry entry) {
            this.entry = entry;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            Deque<Entry> stack = CONTEXT.get();
            if (stack.isEmpty()) {
                closed = true;
                CONTEXT.remove();
                return;
            }
            Entry current = stack.pop();
            if (!entry.equals(current)) {
                CONTEXT.remove();
                throw new IllegalStateException("Mango datasource context stack is corrupted");
            }
            if (stack.isEmpty()) {
                CONTEXT.remove();
            }
            closed = true;
        }
    }

    /** 来源：注解显式声明，或模块包声明的归属库。 */
    public enum Origin {
        EXPLICIT,
        MODULE
    }

    record Entry(String name, Origin origin) {
    }
}
