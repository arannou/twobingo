package com.twobingo.service;

import com.twobingo.exceptions.ForbiddenException;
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
import java.util.NoSuchElementException;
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
            throw new ValidationException("Grid name cannot be empty");
        }
        if (grid.getSize() == null || grid.getSize() <= 0) {
            throw new ValidationException("Grid size must be a positive integer");
        }
        // TBBUG-001: a grid without a cell list is invalid (it was a NullPointerException)
        if (grid.getCells() == null || grid.getCells().isEmpty()) {
            throw new ValidationException("Number of cells cannot be less than 1");
        }
        if (grid.getCells().size() > grid.getSize() * grid.getSize()) {
            throw new ValidationException("Number of cells cannot exceed grid size squared");
        }
        // TBBUG-002: null and blank contents do not count (null was concatenated as "null")
        boolean hasContent = grid.getCells().stream()
                .anyMatch(cell -> cell != null && cell.getContent() != null && !cell.getContent().isBlank());
        if (!hasContent) {
            throw new ValidationException("Total content length of all cells must be at least 1");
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
     * @throws IllegalStateException if the grid is archived (archived grids are read-only, TBBUG-010)
     */
    public Grid updateGrid(@NonNull Long id, Grid gridDetails) throws ValidationException {
        isValidGrid(gridDetails);
        Optional<Grid> existingGrid = gridRepository.findById(id);
        if (existingGrid.isPresent()) {
            Grid grid = existingGrid.get();
            if (Boolean.TRUE.equals(grid.getIsArchived())) {
                logger.warn("Update refused: grid {} is archived", id);
                throw new IllegalStateException("Grid is archived and read-only");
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
        throw new RuntimeException("Grid not found with id: " + id);
    }

    /**
     * Archive or unarchive a grid. Only the grid creator is allowed to do it.
     * Cells and participations are kept untouched.
     */
    public Grid setArchived(@NonNull Long gridId, User user, boolean archived) throws ForbiddenException {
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
            throws ForbiddenException, ValidationException {
        if (joinMode == null) {
            throw new ValidationException("Join mode is required");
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

    private Grid getGridForCreator(@NonNull Long gridId, User user) throws ForbiddenException {
        Grid grid = gridRepository.findById(gridId)
                .orElseThrow(() -> new NoSuchElementException("Grid not found with id: " + gridId));
        if (!grid.isCreatedBy(user)) {
            throw new ForbiddenException("Only the grid creator can perform this action");
        }
        return grid;
    }

    /**
     * Delete a grid with its cells and participations. Only the grid creator is allowed to do it.
     * Players who view the grid receive a 'grid:deleted' event.
     */
    public void deleteGrid(@NonNull Long id, User user) throws ForbiddenException {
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
     *
     * @throws NoSuchElementException if the cell does not exist
     * @throws ForbiddenException     if the requester is not an approved participant
     * @throws IllegalStateException  if the grid is archived
     */
    public Cell checkCell(@NonNull Long cellId, Boolean checked, Requester requester) throws ForbiddenException {
        Cell cell = cellRepository.findById(cellId)
                .orElseThrow(() -> new NoSuchElementException("Cell not found with id: " + cellId));
        Grid grid = cell.getGrid();
        if (grid == null || !participationService.isApprovedParticipant(grid, requester)) {
            throw new ForbiddenException("Only approved participants can check cells");
        }
        if (Boolean.TRUE.equals(grid.getIsArchived())) {
            throw new IllegalStateException("Grid is archived and read-only");
        }
        cell.setIsChecked(Boolean.TRUE.equals(checked));
        Cell saved = cellRepository.save(cell);
        gridSyncService.notifyCellChanged(saved);
        return saved;
    }
}
