# Statuses workflow

## Schema

BACKLOG <-> READY -> OPEN <-> IN_PROGRESS <-> REVIEW <-> TESTING -> DONE
All <-> BLOCKED
Corresponding features are stored in /specifications/features/<status>
When a user-story changes status, its .md file is moved to the correct folder

## Statuses description

Backlog: The user-story (US) is just created, needs to be described functionnaly and technically, estimated and priorized. Acceptance criterias need to be written.
Ready: The US is described functionnaly and technically, estimated and priorized. Acceptance criterias are written. Is not in a sprint yet.
Open: The US is selected for the current sprint. Developper can start to work on it in a dedicated git branch. Once in status 'Open', the US cannot go back to 'ready'
In progress: Developper is currently working on this US.
Review: Developper has finished the required work, the reviewer can verify the code implemented.
Testing: Reviewer has approved the changes, git feature branch is merged in develop branch. The Tester verifies the feature works as expected, in a functionnal point of view.
Done: Functionnal and integration tests succeeded, this is the final status. Once in status 'done' the US remains 'done'. No more work will be needed on it.
Blocked: From all statuses, US can move to status 'Blocked' if something is missing : technical ressource, functionnal answer etc..

## Further changes

This workflow can change if discussed during the sprint retrospective.
