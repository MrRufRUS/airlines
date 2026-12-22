package ru.tsyplakov.airlines.service;

import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.domain.BaseEntity;
import ru.tsyplakov.airlines.exception.InvalidSortException;
import ru.tsyplakov.airlines.exception.NotFoundException;
import ru.tsyplakov.airlines.mapper.ToResponseMapper;

public abstract class BaseService<T extends BaseEntity, R, M extends ToResponseMapper<T, R>> {

    private static final Pattern SORT_PROPERTY =
            Pattern.compile("[a-zA-Z][a-zA-Z0-9]*(\\.[a-zA-Z][a-zA-Z0-9]*)*");

    protected final JpaRepository<T, Long> repository;
    protected final M mapper;

    public BaseService(JpaRepository<T, Long> repository, M mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public R getById(Long id) {
        return mapper.toResponse(findEntityById(id));
    }

    @Transactional(readOnly = true)
    public Page<R> getAll(Pageable pageable) {
        return getPage(pageable, repository::findAll);
    }

    protected Page<R> getPage(Pageable pageable, Function<Pageable, Page<T>> query) {

        Sort sort = pageable.getSort();
        for (Sort.Order order : sort) {
            if (!SORT_PROPERTY.matcher(order.getProperty()).matches()) {
                throw new InvalidSortException(order.getProperty());
            }
        }
        if (sort.getOrderFor("id") == null) {
            pageable =
                    PageRequest.of(
                            pageable.getPageNumber(),
                            pageable.getPageSize(),
                            sort.and(Sort.by("id")));
        }
        Page<T> page;
        try {
            page = query.apply(pageable);
        } catch (PropertyReferenceException ex) {
            throw new InvalidSortException(ex.getPropertyName());
        }
        return page.map(mapper::toResponse);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findEntityById(id));
    }

    protected T findEntityById(Long id) {
        return repository
                .findById(id)
                .orElseThrow(() -> new NotFoundException("Entity with id: " + id + " not found"));
    }
}
