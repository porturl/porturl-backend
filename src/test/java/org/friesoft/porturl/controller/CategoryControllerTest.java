package org.friesoft.porturl.controller;

import org.friesoft.porturl.dto.Category;
import org.friesoft.porturl.dto.UpdateCategorySortModeRequest;
import org.friesoft.porturl.security.CustomGrantedAuthoritiesExtractor;
import org.friesoft.porturl.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CategoryController.class)
class CategoryControllerTest {

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private CategoryService categoryService;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private CustomGrantedAuthoritiesExtractor customGrantedAuthoritiesExtractor;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getCategories_returnsOk() throws Exception {
        when(categoryService.getVisibleCategories(any(), any(), anyBoolean()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));

        mockMvc.perform(get("/api/categories")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void findCategoryById_returnsCategory() throws Exception {
        Category dto = new Category();
        dto.setId(1L);
        dto.setName("Test");

        when(categoryService.findCategoryByIdForCurrentUser(1L)).thenReturn(dto);

        mockMvc.perform(get("/api/categories/1")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void findCategoryById_returnsNotFound() throws Exception {
        when(categoryService.findCategoryByIdForCurrentUser(1L))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        mockMvc.perform(get("/api/categories/1")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void addCategory_success() throws Exception {
        Category requestDto = new Category();
        requestDto.setName("New Cat");

        Category responseDto = new Category();
        responseDto.setId(1L);
        responseDto.setName("New Cat");

        when(categoryService.createCategoryForCurrentUser(any())).thenReturn(responseDto);

        mockMvc.perform(post("/api/categories")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(requestDto))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isCreated());
    }

    @Test
    void addCategory_conflict() throws Exception {
        Category requestDto = new Category();
        requestDto.setName("New Cat");

        when(categoryService.createCategoryForCurrentUser(any()))
                .thenThrow(new DataIntegrityViolationException("Conflict"));

        mockMvc.perform(post("/api/categories")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(requestDto))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isConflict());
    }

    @Test
    void updateCategory_success() throws Exception {
        Category updateDto = new Category();
        updateDto.setName("New");
        updateDto.setApplicationSortMode(Category.ApplicationSortModeEnum.CUSTOM);

        when(categoryService.updateCategoryForCurrentUser(eq(1L), any())).thenReturn(updateDto);

        mockMvc.perform(put("/api/categories/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(updateDto))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void updateCategory_notFound() throws Exception {
        Category updateDto = new Category();
        updateDto.setName("New");

        when(categoryService.updateCategoryForCurrentUser(eq(1L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        mockMvc.perform(put("/api/categories/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(updateDto))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void reorderCategories_success() throws Exception {
        org.friesoft.porturl.dto.CategoryReorderRequest req = new org.friesoft.porturl.dto.CategoryReorderRequest();
        req.setId(1L);
        req.setSortOrder(2);

        mockMvc.perform(post("/api/categories/reorder")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(req)))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());

        verify(categoryService).reorderCategories(any());
    }

    @Test
    void deleteCategory_success() throws Exception {
        mockMvc.perform(delete("/api/categories/1")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        verify(categoryService).deleteCategoryForCurrentUser(1L);
    }

    @Test
    void deleteCategory_notFound() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"))
                .when(categoryService).deleteCategoryForCurrentUser(1L);

        mockMvc.perform(delete("/api/categories/1")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void findApplicationsByCategory_success() throws Exception {
        when(categoryService.getApplicationsByCategory(1L)).thenReturn(List.of());

        mockMvc.perform(get("/api/categories/1/applications")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void reorderApplicationsInCategory_success() throws Exception {
        Category updated = new Category();
        updated.setId(1L);
        updated.setApplicationSortMode(Category.ApplicationSortModeEnum.CUSTOM);
        when(categoryService.reorderApplicationsInCategory(1L, List.of(1L, 2L, 3L))).thenReturn(updated);

        mockMvc.perform(post("/api/categories/1/applications/reorder")
                .contentType(MediaType.APPLICATION_JSON)
                .content("[1, 2, 3]")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());

        verify(categoryService).reorderApplicationsInCategory(1L, List.of(1L, 2L, 3L));
    }

    @Test
    void updateCategorySortMode_success() throws Exception {
        UpdateCategorySortModeRequest req = new UpdateCategorySortModeRequest();
        req.setApplicationSortMode(UpdateCategorySortModeRequest.ApplicationSortModeEnum.CUSTOM);

        Category updated = new Category();
        updated.setId(1L);
        updated.setApplicationSortMode(Category.ApplicationSortModeEnum.CUSTOM);
        when(categoryService.updateCategorySortMode(1L, org.friesoft.porturl.entities.Category.SortMode.CUSTOM))
                .thenReturn(updated);

        mockMvc.perform(put("/api/categories/1/sort-mode")
                .contentType(MediaType.APPLICATION_JSON)
                .content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(req))
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void resetUserLayout_returnsNoContent() throws Exception {
        mockMvc.perform(post("/api/layout/reset")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isNoContent());

        verify(categoryService).resetUserLayout();
    }
}
