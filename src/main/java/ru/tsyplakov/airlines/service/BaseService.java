package ru.tsyplakov.airlines.service;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import ru.tsyplakov.airlines.domain.BaseEntity;
import ru.tsyplakov.airlines.exception.NotFoundException;
import ru.tsyplakov.airlines.mapper.ToResponseMapper;

public abstract class BaseService<T extends BaseEntity, R, M extends ToResponseMapper<T, R>> {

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
    public List<R> getAll() {
        return getAll(Pageable.ofSize(Integer.MAX_VALUE)).getContent();
    }

    @Transactional(readOnly = true)
    public Page<R> getAll(Pageable pageable) {
        Sort sort = pageable.getSort();
        if (sort.getOrderFor("id") == null) {
            pageable = PageRequest.of(
                    pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by("id")));
        }
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findEntityById(id));
    }

    protected T findEntityById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Entity with id: " + id + " not found"));
    }
}
