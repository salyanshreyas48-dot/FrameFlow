package com.example.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.TimelineRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.TimelineProject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProjectsDialogState {
    data object Hidden : ProjectsDialogState
    data class Create(val initialAspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16) : ProjectsDialogState
    data class Rename(val project: TimelineProject) : ProjectsDialogState
    data class ConfirmDelete(val project: TimelineProject) : ProjectsDialogState
    data object Storage : ProjectsDialogState
}

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Ready(
        val projects: List<TimelineProject>,
        val dialogState: ProjectsDialogState,
    ) : ProjectsUiState
}

sealed interface ProjectsEvent {
    data class OpenProject(val projectId: Long) : ProjectsEvent
}

class ProjectsViewModel(
    private val repository: TimelineRepository,
) : ViewModel() {

    private val dialogState = MutableStateFlow<ProjectsDialogState>(ProjectsDialogState.Hidden)
    private val _events = MutableSharedFlow<ProjectsEvent>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<ProjectsUiState> = combine(
        repository.observeProjects(),
        dialogState,
    ) { projects, dialog ->
        ProjectsUiState.Ready(
            projects = projects,
            dialogState = dialog,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProjectsUiState.Loading,
    )

    fun showCreateDialog(initialAspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16) {
        dialogState.value = ProjectsDialogState.Create(initialAspectRatio)
    }

    fun showStorageSheet() {
        dialogState.value = ProjectsDialogState.Storage
    }

    fun showRenameDialog(project: TimelineProject) {
        dialogState.value = ProjectsDialogState.Rename(project)
    }

    fun showDeleteConfirmation(project: TimelineProject) {
        dialogState.value = ProjectsDialogState.ConfirmDelete(project)
    }

    fun dismissDialog() {
        dialogState.value = ProjectsDialogState.Hidden
    }

    fun createProject(
        title: String,
        aspectRatio: AspectRatioPreset,
        targetFps: FrameRatePreset,
        openImmediately: Boolean = true,
    ) {
        viewModelScope.launch {
            val newId = repository.createProject(
                title = title,
                aspectRatio = aspectRatio,
                targetFps = targetFps,
            )
            dialogState.value = ProjectsDialogState.Hidden
            if (openImmediately) {
                _events.emit(ProjectsEvent.OpenProject(newId))
            }
        }
    }

    fun renameProject(projectId: Long, newTitle: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newTitle)
            dialogState.value = ProjectsDialogState.Hidden
        }
    }

    fun duplicateProject(project: TimelineProject, copySuffix: String) {
        viewModelScope.launch {
            repository.duplicateProject(project.id, copySuffix)
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            dialogState.value = ProjectsDialogState.Hidden
        }
    }

    class Factory(
        private val repository: TimelineRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProjectsViewModel(repository) as T
        }
    }
}
