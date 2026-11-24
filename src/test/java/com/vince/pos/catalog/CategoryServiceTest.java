package com.vince.pos.catalog;

import com.vince.pos.audit.AuditAction;
import com.vince.pos.audit.AuditService;
import com.vince.pos.shared.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock private CategoryRepository categoryRepository;
    @Mock private AuditService auditService;
    @InjectMocks private CategoryService service;

    private CategoryRequestDTO request(String name, String prefix) {
        CategoryRequestDTO dto = new CategoryRequestDTO();
        dto.setName(name);
        dto.setPrefix(prefix);
        return dto;
    }

    private void givenSavingAssignsAnId() {
        when(categoryRepository.save(any(Category.class))).thenAnswer(i -> {
            Category category = i.getArgument(0);
            if (category.getId() == null) category.setId(8L);
            return category;
        });
    }

    private Category givenAnExistingCategory() {
        Category category = new Category();
        category.setId(2L);
        category.setName("Pain relief");
        category.setPrefix("PAN");
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(category));
        return category;
    }

    @Test
    void creatingACategoryTrimsTheNameAndUppercasesThePrefix() {
        givenSavingAssignsAnId();

        Category saved = service.create(request("  Pain relief ", " pan "));

        assertThat(saved.getName()).isEqualTo("Pain relief");
        assertThat(saved.getPrefix()).isEqualTo("PAN");
    }

    @Test
    void creatingACategoryIsAudited() {
        givenSavingAssignsAnId();

        service.create(request("Pain relief", "pan"));

        verify(auditService).record(eq(AuditAction.CATEGORY_CREATED), eq("Category"), eq(8L),
                isNull(), contains("PAN"));
    }

    @Test
    void aBlankNameIsRefused() {
        assertThatThrownBy(() -> service.create(request("  ", "PAN")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("name cannot be empty");
        verifyNoInteractions(categoryRepository, auditService);
    }

    @Test
    void aBlankPrefixIsRefused() {
        assertThatThrownBy(() -> service.create(request("Pain relief", " ")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("prefix cannot be empty");
    }

    @Test
    void aPrefixWithSymbolsIsRefused() {
        assertThatThrownBy(() -> service.create(request("Pain relief", "AB-12")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("letters or digits");
    }

    @Test
    void aTooLongPrefixIsRefused() {
        assertThatThrownBy(() -> service.create(request("Pain relief", "ABCDEFG")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("1 to 6");
    }

    @Test
    void anUpdateAuditsAPrefixChangeWithBeforeAndAfter() {
        givenAnExistingCategory();
        givenSavingAssignsAnId();

        service.update(2L, request("Pain relief", "prx"));

        verify(auditService).record(eq(AuditAction.CATEGORY_UPDATED), eq("Category"), eq(2L), isNull(),
                eq("Pain relief: prefix: PAN -> PRX"));
    }

    @Test
    void anUpdateWithNothingChangedSavesAndAuditsNothing() {
        givenAnExistingCategory();

        service.update(2L, request("Pain relief", "pan"));   // same prefix once uppercased

        verify(categoryRepository, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void deletingACategoryIsAudited() {
        Category existing = givenAnExistingCategory();

        service.delete(2L);

        verify(categoryRepository).delete(existing);
        verify(auditService).record(eq(AuditAction.CATEGORY_DELETED), eq("Category"), eq(2L),
                isNull(), eq("Pain relief"));
    }

    @Test
    void deletingACategoryWithProductsGivesAFriendlyMessage() {
        givenAnExistingCategory();
        doThrow(new DataIntegrityViolationException("fk")).when(categoryRepository).flush();

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot be deleted");
        verifyNoInteractions(auditService);
    }
}