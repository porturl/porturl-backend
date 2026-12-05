package org.friesoft.porturl.controller;

import org.friesoft.porturl.api.CategoryApi;
import org.friesoft.porturl.entities.Category;
import org.friesoft.porturl.service.CategoryService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class CategoryController extends BaseController implements CategoryApi {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ResponseEntity<List<org.friesoft.porturl.dto.Category>> findAllCategories(
            Integer page,
            Integer size,
            List<String> sort,
            String filter,
            String range,
            Boolean includeEmpty) {
        return ok(
                categoryService.getVisibleCategories(
                        getPageable(page, size, sort, range),
                        getFilterMap(filter),
                        Boolean.TRUE.equals(includeEmpty)),
                "categories");
    }

    @Override
    public ResponseEntity<org.friesoft.porturl.dto.Category> findCategoryById(Long id) {
        return ResponseEntity.ok(categoryService.findCategoryByIdForCurrentUser(id));
    }

    @Override
    public ResponseEntity<org.friesoft.porturl.dto.Category> addCategory(
            @RequestBody org.friesoft.porturl.dto.Category categoryDto) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(categoryService.createCategoryForCurrentUser(categoryDto));
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @Override
    public ResponseEntity<org.friesoft.porturl.dto.Category> updateCategory(
            Long id,
            @RequestBody org.friesoft.porturl.dto.Category updatedCategoryDto) {
        try {
            return ResponseEntity.ok(categoryService.updateCategoryForCurrentUser(id, updatedCategoryDto));
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @Override
    public ResponseEntity<Void> reorderCategories(
            @RequestBody List<org.friesoft.porturl.dto.CategoryReorderRequest> requests) {
        categoryService.reorderCategories(requests);
        return ResponseEntity.ok().build();
    }

    @Override
    public ResponseEntity<Void> deleteCategory(Long id) {
        categoryService.deleteCategoryForCurrentUser(id);
        return ResponseEntity.ok().build();
    }

    @Override
    public ResponseEntity<List<org.friesoft.porturl.dto.Application>> findApplicationsByCategory(Long id) {
        return ResponseEntity.ok(categoryService.getApplicationsByCategory(id));
    }

    @Override
    public ResponseEntity<org.friesoft.porturl.dto.Category> reorderApplicationsInCategory(
            Long id,
            @RequestBody List<Long> applicationIds) {
        return ResponseEntity.ok(categoryService.reorderApplicationsInCategory(id, applicationIds));
    }

    @Override
    public ResponseEntity<org.friesoft.porturl.dto.Category> updateCategorySortMode(
            Long id,
            @RequestBody org.friesoft.porturl.dto.UpdateCategorySortModeRequest request) {
        Category.SortMode mode = Category.SortMode.valueOf(request.getApplicationSortMode().getValue());
        return ResponseEntity.ok(categoryService.updateCategorySortMode(id, mode));
    }

    @Override
    public ResponseEntity<Void> resetUserLayout() {
        categoryService.resetUserLayout();
        return ResponseEntity.noContent().build();
    }
}
