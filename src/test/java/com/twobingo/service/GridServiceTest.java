package com.twobingo.service;

import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.Cell;
import com.twobingo.model.Grid;
import com.twobingo.model.JoinMode;
import com.twobingo.model.Participation;
import com.twobingo.model.ParticipationStatus;
import com.twobingo.model.User;
import com.twobingo.repository.CellRepository;
import com.twobingo.repository.GridRepository;
import com.twobingo.repository.ParticipationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GridServiceTest {

    @Mock
    private GridRepository gridRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private CellRepository cellRepository;

    @Mock
    private GridSyncService gridSyncService;

    @Mock
    private ParticipationService participationService;

    @InjectMocks
    private GridService gridService;

    @Test
    void getAllGrids_returnsAllGrids() {
        Grid grid = new Grid();
        grid.setId(1L);
        grid.setName("Test Grid");

        when(gridRepository.findAll()).thenReturn(singletonList(grid));

        List<Grid> result = gridService.getAllGrids();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("Test Grid");
    }

    @Test
    void getCellsByGrid_returnsCellsForGrid() {
        Grid grid = new Grid();
        grid.setId(3L);

        Cell cell = new Cell();
        cell.setId(5L);
        cell.setContent("Bingo Cell");

        when(cellRepository.findByGrid_Id(3L)).thenReturn(singletonList(cell));

        List<Cell> result = gridService.getCellsByGrid(grid);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getContent()).isEqualTo("Bingo Cell");
    }

    @Test
    void updateGrid_updatesExistingGrid() {
        Grid existing = new Grid();
        existing.setId(1L);
        existing.setName("Old Name");
        existing.setDescription("Old desc");
        existing.setSize(3);
        existing.setTheme("old-style");
        existing.setColor("blue");
        existing.setIsArchived(false);

        Grid details = new Grid();
        details.setName("New Name");
        details.setDescription("New desc");
        details.setSize(5);
        details.setTheme("new-style");
        details.setColor("red");
        details.setIsArchived(true);
        details.setCells(List.of(new Cell("content")));

        when(gridRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(gridRepository.save(any(Grid.class))).thenAnswer(invocation -> invocation.getArgument(0));

        try {
            Grid result = gridService.updateGrid(1L, details);
            assertThat(result.getName()).isEqualTo("New Name");
            assertThat(result.getDescription()).isEqualTo("New desc");
            assertThat(result.getSize()).isEqualTo(5);
            assertThat(result.getTheme()).isEqualTo("new-style");
            assertThat(result.getColor()).isEqualTo("red");
            // archiving is a dedicated creator-only operation, not part of the generic update
            assertThat(result.getIsArchived()).isFalse();
            verify(gridSyncService).notifyGridUpdated(1L);
        } catch (ValidationException | NotFoundException | ConflictException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void deleteGrid_byCreator_deletesAndNotifiesGridRoom() throws Exception {
        User creator = user(1L);
        Grid grid = gridOwnedBy(creator);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        gridService.deleteGrid(10L, creator);

        verify(gridRepository).delete(grid);
        verify(gridSyncService).notifyGridDeleted(10L);
    }

    @Test
    void deleteGrid_byNonCreator_isForbidden() {
        Grid grid = gridOwnedBy(user(1L));
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> gridService.deleteGrid(10L, user(2L))).isInstanceOf(ForbiddenException.class);
        verify(gridRepository, never()).delete(any(Grid.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void deleteGrid_unknownGrid_throwsNotFound() {
        when(gridRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gridService.deleteGrid(99L, user(1L))).isInstanceOf(NotFoundException.class);
    }

    private static final Requester PLAYER = Requester.ofGuest("player-token");

    private static User user(long id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        return user;
    }

    private static Grid gridOwnedBy(User creator) {
        Grid grid = new Grid();
        grid.setId(10L);
        grid.setName("Grid");
        grid.setCreator(creator);
        return grid;
    }

    @Test
    void setArchived_byCreator_updatesFlag() throws Exception {
        User creator = user(1L);
        Grid grid = gridOwnedBy(creator);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(gridRepository.save(any(Grid.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(gridService.setArchived(10L, creator, true).getIsArchived()).isTrue();
        assertThat(gridService.setArchived(10L, creator, false).getIsArchived()).isFalse();
        verify(gridSyncService, times(2)).notifyGridUpdated(10L);
    }

    @Test
    void setArchived_byNonCreator_isForbidden() {
        Grid grid = gridOwnedBy(user(1L));
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> gridService.setArchived(10L, user(2L), true))
                .isInstanceOf(ForbiddenException.class);
        assertThat(grid.getIsArchived()).isFalse();
        verify(gridRepository, never()).save(any(Grid.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void setJoinMode_toOpen_approvesPendingParticipations() throws Exception {
        User creator = user(1L);
        Grid grid = gridOwnedBy(creator);
        grid.setJoinMode(JoinMode.APPROVAL);
        Participation pending = new Participation(grid, user(2L), "p2", ParticipationStatus.PENDING);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(gridRepository.save(any(Grid.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(participationRepository.findByGridAndStatus(grid, ParticipationStatus.PENDING))
                .thenReturn(List.of(pending));

        Grid result = gridService.setJoinMode(10L, creator, JoinMode.OPEN);

        assertThat(result.getJoinMode()).isEqualTo(JoinMode.OPEN);
        assertThat(pending.getStatus()).isEqualTo(ParticipationStatus.APPROVED);
        verify(participationRepository).saveAll(List.of(pending));
        verify(gridSyncService).notifyGridUpdated(10L);
    }

    @Test
    void setJoinMode_toApproval_keepsParticipations() throws Exception {
        User creator = user(1L);
        Grid grid = gridOwnedBy(creator);
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));
        when(gridRepository.save(any(Grid.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(gridService.setJoinMode(10L, creator, JoinMode.APPROVAL).getJoinMode())
                .isEqualTo(JoinMode.APPROVAL);
        verify(participationRepository, never()).findByGridAndStatus(any(), any());
    }

    @Test
    void setJoinMode_byNonCreator_isForbidden() {
        Grid grid = gridOwnedBy(user(1L));
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThatThrownBy(() -> gridService.setJoinMode(10L, user(2L), JoinMode.APPROVAL))
                .isInstanceOf(ForbiddenException.class);
        assertThat(grid.getJoinMode()).isEqualTo(JoinMode.OPEN);
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void checkCell_onArchivedGrid_isRejected() {
        Grid grid = gridOwnedBy(user(1L));
        grid.setIsArchived(true);
        Cell cell = new Cell("content");
        cell.setGrid(grid);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        assertThatThrownBy(() -> gridService.checkCell(5L, true, PLAYER)).isInstanceOf(ConflictException.class);
        verify(cellRepository, never()).save(any(Cell.class));
        verifyNoInteractions(gridSyncService);
    }

    private static Grid validGrid(String... contents) {
        Grid grid = new Grid();
        grid.setName("My grid");
        grid.setSize(3);
        List<Cell> cells = new ArrayList<>();
        for (String content : contents) {
            cells.add(new Cell(content));
        }
        grid.setCells(cells);
        return grid;
    }

    @Test
    void getGridById_returnsRepositoryResult() {
        Grid grid = gridOwnedBy(user(1L));
        when(gridRepository.findById(10L)).thenReturn(Optional.of(grid));

        assertThat(gridService.getGridById(10L)).contains(grid);
    }

    @Test
    void createGrid_savesGridAndLinksCells() throws Exception {
        Grid grid = validGrid("a", "b");
        when(cellRepository.save(any(Cell.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(gridRepository.save(grid)).thenAnswer(invocation -> {
            Grid saved = invocation.getArgument(0);
            saved.setId(42L);
            return saved;
        });

        Grid result = gridService.createGrid(grid);

        assertThat(result.getId()).isEqualTo(42L);
        assertThat(result.getCells()).allSatisfy(cell -> assertThat(cell.getGrid()).isSameAs(result));
        // each cell is saved once before and once after being linked to the grid
        verify(cellRepository, times(4)).save(any(Cell.class));
    }

    @Test
    void createGrid_withEmptyName_isRejected() {
        Grid grid = validGrid("a");
        grid.setName("");

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Grid name cannot be empty");
        verify(gridRepository, never()).save(any(Grid.class));
    }

    @Test
    void createGrid_withNonPositiveSize_isRejected() {
        Grid grid = validGrid("a");
        grid.setSize(0);

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Grid size must be between 1 and 5");
    }

    @Test
    void createGrid_withoutCells_isRejected() {
        Grid grid = validGrid();

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Number of cells cannot be less than 1");
    }

    @Test
    void createGrid_withMoreCellsThanSizeSquared_isRejected() {
        Grid grid = validGrid("a", "b", "c", "d", "e");
        grid.setSize(2);

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Number of cells cannot exceed grid size squared");
    }

    @Test
    void createGrid_withOnlyEmptyCells_isRejected() {
        Grid grid = validGrid("", "");

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Total content length of all cells must be at least 1");
    }

    @Test
    void updateGrid_withInvalidDetails_isRejected() {
        Grid details = validGrid("a");
        details.setName(null);

        assertThatThrownBy(() -> gridService.updateGrid(1L, details)).isInstanceOf(ValidationException.class);
        verify(gridRepository, never()).save(any(Grid.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void updateGrid_onArchivedGrid_isRejectedAndGridUnchanged() {
        // TBBUG-010: an archived grid is read-only
        Grid archived = new Grid();
        archived.setId(1L);
        archived.setName("Old name");
        archived.setIsArchived(true);
        when(gridRepository.findById(1L)).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> gridService.updateGrid(1L, validGrid("a")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("archived");
        assertThat(archived.getName()).isEqualTo("Old name");
        verify(gridRepository, never()).save(any(Grid.class));
        verify(cellRepository, never()).save(any(Cell.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void updateGrid_unknownGrid_throws() {
        when(gridRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gridService.updateGrid(99L, validGrid("a")))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Grid not found");
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void setArchived_unknownGrid_throwsNotFound() {
        when(gridRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gridService.setArchived(99L, user(1L), true))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void setJoinMode_withNullMode_isRejected() {
        assertThatThrownBy(() -> gridService.setJoinMode(10L, user(1L), null))
                .isInstanceOf(ValidationException.class);
        verifyNoInteractions(gridRepository, gridSyncService);
    }

    @Test
    void checkCell_updatesFlagAndNotifiesGridRoom() throws Exception {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(3);
        stubFullGrid(3);
        Cell cell = new Cell("content");
        cell.setId(5L);
        cell.setGrid(grid);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(cellRepository.save(cell)).thenReturn(cell);
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        Cell result = gridService.checkCell(5L, true, PLAYER);

        assertThat(result.getIsChecked()).isTrue();
        verify(gridSyncService).notifyCellChanged(cell);
    }

    @Test
    void checkCell_lastCell_notifiesGridCompleted() throws Exception {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(3);
        stubFullGrid(3);
        Cell cell = new Cell("content");
        cell.setId(5L);
        cell.setGrid(grid);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(cellRepository.save(cell)).thenReturn(cell);
        when(cellRepository.countByGrid_IdAndIsCheckedTrue(10L)).thenReturn(9L);
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        gridService.checkCell(5L, true, PLAYER);

        verify(gridSyncService).notifyCellChanged(cell);
        verify(gridSyncService).notifyGridCompleted(10L);
    }

    @Test
    void checkCell_notAllCellsChecked_doesNotNotifyCompleted() throws Exception {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(3);
        stubFullGrid(3);
        Cell cell = new Cell("content");
        cell.setId(5L);
        cell.setGrid(grid);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(cellRepository.save(cell)).thenReturn(cell);
        when(cellRepository.countByGrid_IdAndIsCheckedTrue(10L)).thenReturn(8L);
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        gridService.checkCell(5L, true, PLAYER);

        verify(gridSyncService, never()).notifyGridCompleted(any());
    }

    @Test
    void checkCell_uncheckOrCheckAgain_doesNotNotifyCompleted() throws Exception {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(3);
        stubFullGrid(3);
        Cell cell = new Cell("content");
        cell.setId(5L);
        cell.setGrid(grid);
        cell.setIsChecked(true);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(cellRepository.save(cell)).thenReturn(cell);
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        gridService.checkCell(5L, true, PLAYER);
        gridService.checkCell(5L, false, PLAYER);

        verify(gridSyncService, never()).notifyGridCompleted(any());
        verify(cellRepository, never()).countByGrid_IdAndIsCheckedTrue(any());
    }

    @Test
    void isGridComplete_needsSizeTimesSizeCheckedCells() {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(4);
        when(cellRepository.countByGrid_IdAndIsCheckedTrue(10L)).thenReturn(15L, 16L);

        assertThat(gridService.isGridComplete(grid)).isFalse();
        assertThat(gridService.isGridComplete(grid)).isTrue();
        assertThat(gridService.isGridComplete(null)).isFalse();
    }

    @Test
    void checkCell_gridWithEmptyCells_isRejected() {
        Grid grid = gridOwnedBy(user(1L));
        grid.setSize(3);
        Cell cell = new Cell("content");
        cell.setId(5L);
        cell.setGrid(grid);
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            cells.add(new Cell("c" + i));
        }
        cells.add(new Cell("  "));
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(cellRepository.findByGrid_Id(10L)).thenReturn(cells);
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(true);

        assertThatThrownBy(() -> gridService.checkCell(5L, true, PLAYER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("empty cells");
        verify(cellRepository, never()).save(any(Cell.class));
        verifyNoInteractions(gridSyncService);
    }

    /** The grid 10 has size x size cells with a content. */
    private void stubFullGrid(int size) {
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < size * size; i++) {
            cells.add(new Cell("c" + i));
        }
        when(cellRepository.findByGrid_Id(10L)).thenReturn(cells);
    }

    @Test
    void checkCell_unknownCell_throws() {
        when(cellRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> gridService.checkCell(99L, true, PLAYER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Cell not found");
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void checkCell_byNonApprovedParticipant_isForbidden() {
        Grid grid = gridOwnedBy(user(1L));
        Cell cell = new Cell("content");
        cell.setGrid(grid);
        when(cellRepository.findById(5L)).thenReturn(Optional.of(cell));
        when(participationService.isApprovedParticipant(grid, PLAYER)).thenReturn(false);

        assertThatThrownBy(() -> gridService.checkCell(5L, true, PLAYER)).isInstanceOf(ForbiddenException.class);
        verify(cellRepository, never()).save(any(Cell.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void createGrid_withoutCellList_isRejected() {
        Grid grid = validGrid();
        grid.setCells(null);

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cells cannot be less than 1");
    }

    @Test
    void createGrid_withOnlyNullOrBlankContents_isRejected() {
        Grid grid = validGrid(null, null, "   ");

        assertThatThrownBy(() -> gridService.createGrid(grid))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("content length");
    }

    @Test
    void updateGrid_withCellOfAnotherGrid_isRejectedBeforeAnySave() {
        // TBBUG-014
        Grid grid = validGrid("a");
        grid.setId(1L);
        Cell own = new Cell("mine");
        own.setId(5L);
        when(gridRepository.findById(1L)).thenReturn(Optional.of(grid));
        when(cellRepository.findByGrid_Id(1L)).thenReturn(List.of(own));
        Cell ownUpdate = new Cell("changed");
        ownUpdate.setId(5L);
        Cell foreign = new Cell("hacked");
        foreign.setId(77L);
        Grid details = validGrid("a");
        details.setCells(List.of(ownUpdate, foreign));

        assertThatThrownBy(() -> gridService.updateGrid(1L, details))
                .isInstanceOfSatisfying(NotFoundException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CELL_NOT_FOUND));

        assertThat(own.getContent()).isEqualTo("mine");
        verify(gridRepository, never()).save(any(Grid.class));
        verify(cellRepository, never()).save(any(Cell.class));
        verifyNoInteractions(gridSyncService);
    }

    @Test
    void updateGrid_updatesOwnCellAndAddsNewOne() throws Exception {
        Grid grid = validGrid("a");
        grid.setId(1L);
        Cell own = new Cell("old");
        own.setId(5L);
        when(gridRepository.findById(1L)).thenReturn(Optional.of(grid));
        when(gridRepository.save(any(Grid.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cellRepository.findByGrid_Id(1L)).thenReturn(List.of(own));
        Cell ownUpdate = new Cell("changed");
        ownUpdate.setId(5L);
        ownUpdate.setIsChecked(null);
        Grid details = validGrid("a");
        details.setSize(2);
        details.setCells(new ArrayList<>(java.util.Arrays.asList(ownUpdate, null, new Cell("new"))));

        gridService.updateGrid(1L, details);

        assertThat(own.getContent()).isEqualTo("changed");
        assertThat(own.getIsChecked()).isFalse();
        verify(cellRepository, times(2)).save(any(Cell.class));
    }

    @Test
    void updateGrid_newCellsOverTheGridSize_isRejected() {
        Grid grid = validGrid("a");
        grid.setId(1L);
        Cell own = new Cell("only one");
        own.setId(5L);
        when(gridRepository.findById(1L)).thenReturn(Optional.of(grid));
        when(cellRepository.findByGrid_Id(1L)).thenReturn(List.of(own));
        Grid details = validGrid("a");
        details.setSize(1);
        details.setCells(List.of(new Cell("one more")));

        assertThatThrownBy(() -> gridService.updateGrid(1L, details))
                .isInstanceOfSatisfying(ValidationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_CELLS));
        verify(cellRepository, never()).save(any(Cell.class));
    }

    @Test
    void createGrid_withTooLongTexts_isRejected() {
        Grid name = validGrid("a");
        name.setName("n".repeat(256));
        Grid description = validGrid("a");
        description.setDescription("d".repeat(1001));
        Grid theme = validGrid("a");
        theme.setTheme("t".repeat(101));
        Grid color = validGrid("a");
        color.setColor("c".repeat(51));
        Grid content = validGrid("c".repeat(1001));

        for (Grid grid : List.of(name, description, theme, color, content)) {
            assertThatThrownBy(() -> gridService.createGrid(grid))
                    .isInstanceOfSatisfying(ValidationException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TEXT_TOO_LONG));
        }
        verifyNoInteractions(gridRepository, cellRepository);
    }

    @Test
    void createGrid_withSizeOverTheMaximum_isRejected() {
        // 65536 x 65536 is 0 with an int: the old check was not reliable for big sizes
        for (int size : new int[] { 6, 65536 }) {
            Grid grid = validGrid("a");
            grid.setSize(size);
            assertThatThrownBy(() -> gridService.createGrid(grid))
                    .isInstanceOfSatisfying(ValidationException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.GRID_SIZE_INVALID));
        }
    }
}
