### Grid
- `id` — primary key
- `name` — grid name
- `description` — grid description
- `size` — size of the grid
- `style` — display style
- `color` — grid color
- `isArchived` — archive status
- `creator_id` — reference to the `User` who created the grid
- `createdAt` — creation timestamp
- `shareURL` — random UUID used for invitations
### User
- `id` — primary key
- `username` — user name
- `avatarImagePath` — optional avatar path
- `password` — hashed password
- `createdAt` — creation timestamp
### Cell
- `id` — primary key
- `grid_id` — reference to the grid
- `content` — cell text
- `isChecked` — whether the cell is marked
- `createdAt` — creation timestamp
### Participation
- `id` — primary key
- `grid` — grid reference
- `user` — user reference
- `pseudo` — participant pseudonym
- `color` — participant color
- `isApproved` — approval status
- `createdAt` — creation timestamp
