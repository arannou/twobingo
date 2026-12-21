package com.twobingo.service;

import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class GridService {

    @Autowired
    private GridRepository gridRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private CellRepository cellRepository;

    @Autowired
    private GridSyncService gridSyncService;

    @Autowired
    private ParticipationService participationService;

    private static final Logger logger = LoggerFactory.getLogger(GridService.class);

    public List<Grid> getAllGrids() {
        return gridRepository.findAll();
    }

    public Optional<Grid> getGridById(Long id) {
        return gridRepository.findById(id);
    }

    public List<Grid> getGridsByCreator(User creator) {
        return gridRepository.findByCreator(creator);
    }

    private Boolean isValidGrid(Grid grid) throws ValidationException {
        if (grid.getName() == null || grid.getName().isEmpty()) {
            throw new ValidationException(ErrorCode.GRID_NAME_REQUIRED);
        }
        if (grid.getSize() == null || grid.getSize() <= 0) {
            throw new ValidationException(ErrorCode.GRID_SIZE_INVALID);
        }
        // TBBUG-001: a grid without a cell list is invalid (it was a NullPointerException)
        if (grid.getCells() == null || grid.getCells().isEmpty()) {
            throw new ValidationException(ErrorCode.CELLS_REQUIRED);
        }
        if (grid.getCells().size() > grid.getSize() * grid.getSize()) {
            throw new ValidationException(ErrorCode.TOO_MANY_CELLS);
        }
        // TBBUG-002: null and blank contents do not count (null was concatenated as "null")
        boolean hasContent = grid.getCells().stream()
                .anyMatch(cell -> cell != null && cell.getContent() != null && !cell.getContent().isBlank());
        if (!hasContent) {
            throw new ValidationException(ErrorCode.CELL_CONTENT_REQUIRED);
        }

        return true;
    }
    public Grid createGrid(Grid grid) throws ValidationException {
        isValidGrid(grid);
        // for each cell in grid.cells, create a new Cell object and set its grid
        // reference to the created grid
        List<Cell> createdCells = new ArrayList<>();
        if (grid.getCells() != null) {
            for (Cell cell : grid.getCells()) {
                if (cell == null)
                    continue;
                createdCells.add(cellRepository.save(cell));
            }
        }
        Grid createdGrid = gridRepository.save(grid);
        for (Cell cell : createdCells) {
            cell.setGrid(createdGrid);
            cellRepository.save(cell);
        }
        return createdGrid;
    }

    /**
     * Update the name, description, size, theme, color and cells of a grid.
     *
     * @throws ValidationException   if the new grid data is not valid
     * @throws ConflictException     if the grid is archived (GRID_READ_ONLY):
     *                               archived grids are read-only (TBBUG-010)
     */
    public Grid updateGrid(@NonNull Long id, Grid gridDetails) throws ValidationException, NotFoundException, ConflictException {
        isValidGrid(gridDetails);
        Optional<Grid> existingGrid = gridRepository.findById(id);
        if (existingGrid.isPresent()) {
            Grid grid = existingGrid.get();
            if (Boolean.TRUE.equals(grid.getIsArchived())) {
                logger.warn("Update refused: grid {} is archived", id);
                throw new ConflictException(ErrorCode.GRID_READ_ONLY);
            }
            grid.setName(gridDetails.getName());
            grid.setDescription(gridDetails.getDescription());
            grid.setSize(gridDetails.getSize());
            grid.setTheme(gridDetails.getTheme());
            grid.setColor(gridDetails.getColor());
            // isArchived, joinMode and creator are not editable here: archive and join mode
            // have dedicated creator-only operations, the creator never changes.
            Grid updatedGrid = gridRepository.save(grid);
            for (Cell cellDetails : gridDetails.getCells()) {
                Long cellId = cellDetails.getId();
                Cell cell = new Cell();
                if (cellId != null) {
                    Optional<Cell> cellOpt = cellRepository.findById(cellId);
                    if (cellOpt.isPresent()) {
                        cell = cellOpt.get();
                    }
                }
                cell.setContent(cellDetails.getContent());
                cell.setIsChecked(cellDetails.getIsChecked());
                cell.setPosition(cellDetails.getPosition());
                cell.setGrid(updatedGrid);

                cellRepository.save(cell);

            }
            gridSyncService.notifyGridUpdated(updatedGrid.getId());
            return updatedGrid;
        }
        throw new NotFoundException(ErrorCode.GRID_NOT_FOUND);
    }

    /**
     * Archive or unarchive a grid. Only the grid creator is allowed to do it.
     * Cells and participations are kept untouched.
     */
    public Grid setArchived(@NonNull Long gridId, User user, boolean archived)
            throws ForbiddenException, NotFoundException {
        Grid grid = getGridForCreator(gridId, user);
        grid.setIsArchived(archived);
        Grid saved = gridRepository.save(grid);
        gridSyncService.notifyGridUpdated(gridId);
        return saved;
    }

    /**
     * Change the join mode of a grid. Only the grid creator is allowed to do it.
     * Switching to OPEN automatically approves all pending participations.
     */
    public Grid setJoinMode(@NonNull Long gridId, User user, JoinMode joinMode)
            throws ForbiddenException, ValidationException, NotFoundException {
        if (joinMode == null) {
            throw new ValidationException(ErrorCode.JOIN_MODE_INVALID);
        }
        Grid grid = getGridForCreator(gridId, user);
        grid.setJoinMode(joinMode);
        Grid saved = gridRepository.save(grid);
        if (joinMode == JoinMode.OPEN) {
            List<Participation> pending = participationRepository.findByGridAndStatus(grid,
                    ParticipationStatus.PENDING);
            pending.forEach(p -> p.setStatus(ParticipationStatus.APPROVED));
            participationRepository.saveAll(pending);
        }
        gridSyncService.notifyGridUpdated(gridId);
        return saved;
    }

    private Grid getGridForCreator(@NonNull Long gridId, User user) throws ForbiddenException, NotFoundException {
        Grid grid = gridRepository.findById(gridId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.GRID_NOT_FOUND));
        if (!grid.isCreatedBy(user)) {
            throw new ForbiddenException(ErrorCode.CREATOR_ONLY);
        }
        return grid;
    }

    /**
     * Delete a grid with its cells and participations. Only the grid creator is allowed to do it.
     * Players who view the grid receive a 'grid:deleted' event.
     */
    public void deleteGrid(@NonNull Long id, User user) throws ForbiddenException, NotFoundException {
        Grid grid = getGridForCreator(id, user);
        gridRepository.delete(grid);
        logger.info("Grid {} deleted by user {}", id, user.getId());
        gridSyncService.notifyGridDeleted(id);
    }

    public List<Cell> getCellsByGrid(Grid grid) {
        return cellRepository.findByGrid_Id(grid.getId());
    }

    /**
     * Check or un-check a cell. Only approved participants of the grid can do it (TBBUG-003),
     * and archived grids are read-only.
     * A grid with empty cells cannot be played (decision 2026-12-19 #2).
     * When this check makes the grid complete (see {@link #isGridComplete(Grid)}), the room also gets
     * {@code grid:completed} (TB-21).
     *
     * @throws NotFoundException  if the cell does not exist
     * @throws ForbiddenException     if the requester is not an approved participant
     * @throws ConflictException  if the grid is archived, or has empty cells
     */
    public Cell checkCell(@NonNull Long cellId, Boolean checked, Requester requester)
            throws ForbiddenException, NotFoundException, ConflictException {
        Cell cell = cellRepository.findById(cellId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.CELL_NOT_FOUND));
        Grid grid = cell.getGrid();
        if (grid == null || !participationService.isApprovedParticipant(grid, requester)) {
            throw new ForbiddenException(ErrorCode.APPROVED_PARTICIPANT_ONLY);
        }
        if (Boolean.TRUE.equals(grid.getIsArchived())) {
            throw new ConflictException(ErrorCode.GRID_READ_ONLY);
        }
        if (!isGridFull(grid)) {
            throw new ConflictException(ErrorCode.GRID_NOT_FULL);
        }
        boolean wasChecked = Boolean.TRUE.equals(cell.getIsChecked());
        cell.setIsChecked(Boolean.TRUE.equals(checked));
        Cell saved = cellRepository.save(cell);
        gridSyncService.notifyCellChanged(saved);
        // only the check that completes the grid sends the event, not a second check of the same cell
        if (!wasChecked && Boolean.TRUE.equals(saved.getIsChecked()) && isGridComplete(grid)) {
            logger.info("Grid {} is complete", grid.getId());
            gridSyncService.notifyGridCompleted(grid.getId());
        }
        return saved;
    }

    /**
     * A grid can be played only when all its size x size cells have a content (decision 2026-12-19 #2).
     * The creator can still save a grid with empty cells, and fill them later.
     */
    public boolean isGridFull(Grid grid) {
        if (grid == null || grid.getId() == null || grid.getSize() == null || grid.getSize() <= 0) {
            return false;
        }
        long needed = (long) grid.getSize() * grid.getSize();
        long filled = cellRepository.findByGrid_Id(grid.getId()).stream()
                .filter(cell -> cell.getContent() != null && !cell.getContent().isBlank())
                .count();
        return filled >= needed;
    }

    /**
     * TB-21: the players win together when all the cells of the grid are checked,
     * that is size x size checked cells (9 for a 3x3 grid).
     */
    public boolean isGridComplete(Grid grid) {
        if (grid == null || grid.getId() == null || grid.getSize() == null || grid.getSize() <= 0) {
            return false;
        }
        long needed = (long) grid.getSize() * grid.getSize();
        return cellRepository.countByGrid_IdAndIsCheckedTrue(grid.getId()) >= needed;
    }
}
