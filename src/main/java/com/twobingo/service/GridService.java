package com.twobingo.service;

import com.twobingo.exceptions.ConflictException;
import com.twobingo.exceptions.ErrorCode;
import com.twobingo.exceptions.ForbiddenException;
import com.twobingo.exceptions.NotFoundException;
import com.twobingo.exceptions.ValidationException;
import com.twobingo.model.Cell;
import com.twobingo.model.CellOrder;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    /** Biggest grid that the editor can create (5x5). */
    static final int MAX_GRID_SIZE = 5;

    // same as the length of the columns
    static final int MAX_NAME_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 1000;
    static final int MAX_THEME_LENGTH = 100;
    static final int MAX_COLOR_LENGTH = 50;
    static final int MAX_CONTENT_LENGTH = 1000;

    /** TB-19: refuse a text that does not fit in its column (it was an error 500). */
    private static void checkLength(String field, String text, int max) throws ValidationException {
        if (text != null && text.length() > max) {
            throw new ValidationException(ErrorCode.TEXT_TOO_LONG,
                    field + " cannot be longer than " + max + " characters");
        }
    }

    private Boolean isValidGrid(Grid grid) throws ValidationException {
        if (grid.getName() == null || grid.getName().isEmpty()) {
            throw new ValidationException(ErrorCode.GRID_NAME_REQUIRED);
        }
        if (grid.getSize() == null || grid.getSize() <= 0 || grid.getSize() > MAX_GRID_SIZE) {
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
        checkLength("Name", grid.getName(), MAX_NAME_LENGTH);
        checkLength("Description", grid.getDescription(), MAX_DESCRIPTION_LENGTH);
        checkLength("Theme", grid.getTheme(), MAX_THEME_LENGTH);
        checkLength("Color", grid.getColor(), MAX_COLOR_LENGTH);
        for (Cell cell : grid.getCells()) {
            if (cell != null) {
                checkLength("Cell content", cell.getContent(), MAX_CONTENT_LENGTH);
            }
        }

        return true;
    }

    /**
     * The existing cells of a grid by id, after checking that the update only touches this grid (TBBUG-014):
     * a cell id of another grid is refused like an unknown id, and new cells cannot make the grid bigger than
     * its size. The cells outside of the new size do not count, they are deleted (TBBUG-020).
     * Nothing is saved before this check.
     */
    private Map<Long, Cell> checkCellsOfGrid(Long gridId, Grid gridDetails)
            throws ValidationException, NotFoundException {
        Map<Long, Cell> existingCells = new HashMap<>();
        for (Cell cell : cellRepository.findByGrid_Id(gridId)) {
            existingCells.put(cell.getId(), cell);
        }
        long newCells = 0;
        Map<Long, Integer> positions = new HashMap<>();
        existingCells.forEach((cellId, cell) -> positions.put(cellId, cell.getPosition()));
        for (Cell cell : gridDetails.getCells()) {
            if (cell == null) {
                continue;
            }
            if (cell.getId() == null) {
                newCells++;
            } else if (!existingCells.containsKey(cell.getId())) {
                logger.warn("Update refused: cell {} is not in grid {}", cell.getId(), gridId);
                throw new NotFoundException(ErrorCode.CELL_NOT_FOUND);
            } else {
                positions.put(cell.getId(), cell.getPosition());
            }
        }
        long keptCells = positions.values().stream()
                .filter(position -> !isOutside(position, gridDetails.getSize()))
                .count();
        if (newCells > 0 && keptCells + newCells > (long) gridDetails.getSize() * gridDetails.getSize()) {
            throw new ValidationException(ErrorCode.TOO_MANY_CELLS);
        }
        return existingCells;
    }

    /** A position after the last cell of a size x size grid; the positions start at 1. */
    private static boolean isOutside(Integer position, int size) {
        return position != null && position > size * size;
    }

    /**
     * When a game is started (at least one cell is checked), the cells do not move any more for the players
     * (decision 2026-12-23): the cell order is locked, and also the size of a random grid, because the random order
     * depends on it (see {@link com.twobingo.model.CellShuffler}).
     */
    private static void checkCellOrderNotLocked(Grid grid, Grid gridDetails, Map<Long, Cell> existingCells)
            throws ConflictException {
        boolean orderChanges = gridDetails.getCellOrder() != null && gridDetails.getCellOrder() != grid.getCellOrder();
        boolean shuffleChanges = grid.getCellOrder() == CellOrder.RANDOM
                && !gridDetails.getSize().equals(grid.getSize());
        if (!orderChanges && !shuffleChanges) {
            return;
        }
        if (existingCells.values().stream().anyMatch(cell -> Boolean.TRUE.equals(cell.getIsChecked()))) {
            logger.warn("Update refused: the game of grid {} is started, its cell order is locked", grid.getId());
            throw new ConflictException(ErrorCode.CELL_ORDER_LOCKED);
        }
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
                cell.setIsChecked(Boolean.TRUE.equals(cell.getIsChecked()));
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
     * Update the name, description, size, theme, color, cell order and cells of a grid.
     * The cell order does not change if it is not sent (TB-20). The checks of the cells never change (TBBUG-016).
     * With a smaller size, the cells outside of the grid are deleted: they were hidden, but still counted to know if
     * the grid is full or complete (TBBUG-020). All the changes are one transaction.
     *
     * @throws ValidationException   if the new grid data is not valid
     * @throws ConflictException     if the grid is archived (GRID_READ_ONLY):
     *                               archived grids are read-only (TBBUG-010);
     *                               or if the cells would move during a game (CELL_ORDER_LOCKED, TB-20)
     * @throws NotFoundException     if the grid does not exist, or if a cell id is not a cell of this grid
     *                               (TBBUG-014)
     */
    @Transactional(rollbackFor = Exception.class)
    public Grid updateGrid(@NonNull Long id, Grid gridDetails) throws ValidationException, NotFoundException, ConflictException {
        isValidGrid(gridDetails);
        Optional<Grid> existingGrid = gridRepository.findById(id);
        if (existingGrid.isPresent()) {
            Grid grid = existingGrid.get();
            if (Boolean.TRUE.equals(grid.getIsArchived())) {
                logger.warn("Update refused: grid {} is archived", id);
                throw new ConflictException(ErrorCode.GRID_READ_ONLY);
            }
            Map<Long, Cell> existingCells = checkCellsOfGrid(id, gridDetails);
            checkCellOrderNotLocked(grid, gridDetails, existingCells);
            grid.setName(gridDetails.getName());
            grid.setDescription(gridDetails.getDescription());
            grid.setSize(gridDetails.getSize());
            grid.setTheme(gridDetails.getTheme());
            grid.setColor(gridDetails.getColor());
            if (gridDetails.getCellOrder() != null) {
                grid.setCellOrder(gridDetails.getCellOrder());
            }
            // isArchived, joinMode and creator are not editable here: archive and join mode
            // have dedicated creator-only operations, the creator never changes.
            Grid updatedGrid = gridRepository.save(grid);
            for (Cell cellDetails : gridDetails.getCells()) {
                if (cellDetails == null) {
                    continue;
                }
                Cell cell = cellDetails.getId() != null ? existingCells.get(cellDetails.getId()) : new Cell();
                cell.setContent(cellDetails.getContent());
                // isChecked is not editable here: the editor may have an old state, and the checks of the players
                // made since then would be lost (TBBUG-016). See checkCell.
                cell.setPosition(cellDetails.getPosition());
                cell.setGrid(updatedGrid);

                cellRepository.save(cell);

            }
            // the cells leave the list of the grid, and orphanRemoval deletes them
            if (updatedGrid.getCells() != null) {
                updatedGrid.getCells().removeIf(cell -> isOutside(cell.getPosition(), updatedGrid.getSize()));
            }
            gridSyncService.notifyGridUpdated(updatedGrid.getId());
            return updatedGrid;
        }
        throw new NotFoundException(ErrorCode.GRID_NOT_FOUND);
    }

    /**
     * Archive or unarchive a grid. Only the grid creator is allowed to do it.
     * Cells and participations are kept untouched. This is not an activity of the grid (decision 2026-12-25): a grid
     * not played for 12 months is deleted by the next cleanup after it is archived (TB-16).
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
        gridRepository.updateLastActivityAt(grid.getId(), LocalDateTime.now());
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
