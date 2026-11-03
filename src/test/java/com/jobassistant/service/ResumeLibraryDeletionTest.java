package com.jobassistant.service;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest @ActiveProfiles("test") @Import({ResumeService.class,WorkspaceService.class,ResumeDeletionGuard.class,OriginalResumePdf.class})
class ResumeLibraryDeletionTest {
    @Autowired ResumeService resumes;@Autowired WorkspaceService workspace;
    @Autowired ResumeRepository originals;@Autowired WorkspaceItemRepository items;@Autowired UserRepository users;@Autowired ApplicationDraftRepository drafts;
    @MockitoBean CurrentUserService current;
    @Autowired org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager entityManager;
    User user;Resume original;
    @BeforeEach void setup(){user=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("fixture").build());when(current.getCurrentUserId()).thenReturn(user.getId());when(current.getCurrentUser()).thenReturn(user);original=originals.saveAndFlush(Resume.builder().user(user).title("Original").content("Candidate\n- Maintained records.").format("TEXT").build());}
    WorkspaceService.ItemResponse version(){return workspace.save(null,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.RESUME_VERSION,"Draft",original.getContent(),null,original.getId(),null));}
    @Test void tailoredDeletionIsRecoverableAndKeepsApplicationBytesAndLatex(){
        var version=version();var entity=items.findById(version.id()).orElseThrow();entity.setLatexSource("retained exact source");entity.setOriginalLatexSource("retained original source");items.saveAndFlush(entity);
        var preparation=drafts.saveAndFlush(ApplicationDraft.builder().user(user).resume(original).snapshotJson("{\"attachment\":\"exact saved application bytes\"}").build());
        workspace.delete(version.id());entityManager.clear();assertThat(items.findById(version.id())).isEmpty();assertThat(workspace.list()).isEmpty();assertThat(workspace.trash()).hasSize(1);assertThat(workspace.trash().getFirst().latexSource()).isEqualTo("retained exact source");
        assertThat(drafts.findById(preparation.getId()).orElseThrow().getSnapshotJson()).contains("exact saved application bytes");
        var restored=workspace.restore(version.id());assertThat(restored.content()).isEqualTo(original.getContent());assertThat(restored.latexSource()).isEqualTo("retained exact source");assertThat(workspace.trash()).isEmpty();
    }
    @Test void unusedOriginalDeletesAndAnAlreadyDeletedIdReturns404(){resumes.delete(original.getId());assertThat(originals.findById(original.getId())).isEmpty();assertStatus(404,()->resumes.delete(original.getId()));}
    @Test void referencedOriginalAndLegacyVersionsAreProtected(){var version=version();assertStatus(409,()->resumes.delete(original.getId()));assertThat(items.findById(version.id())).isPresent();workspace.delete(version.id());assertStatus(409,()->resumes.delete(original.getId()));}
    @Test void applicationReferencePreventsDeletingOriginal(){drafts.saveAndFlush(ApplicationDraft.builder().user(user).resume(original).snapshotJson("{\"resumeId\":"+original.getId()+"}").build());assertStatus(409,()->resumes.delete(original.getId()));assertThat(originals.findById(original.getId())).isPresent();}
    @Test void legacyResumeVersionsNeverCascadeAway(){var legacy=originals.saveAndFlush(Resume.builder().user(user).baseResume(original).title("Legacy version").content("Retained evidence").build());assertStatus(409,()->resumes.delete(original.getId()));assertThat(originals.findById(legacy.getId())).isPresent();}
    @Test void anotherUserCannotDeleteOrRestoreAndRepeatedDeleteIs404(){var version=version();workspace.delete(version.id());assertStatus(404,()->workspace.delete(version.id()));var other=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("fixture").build());when(current.getCurrentUserId()).thenReturn(other.getId());assertStatus(404,()->resumes.delete(original.getId()));assertStatus(404,()->workspace.restore(version.id()));assertThat(workspace.trash()).isEmpty();}
    private void assertStatus(int code,Runnable work){assertThatThrownBy(work::run).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(code));}
}
