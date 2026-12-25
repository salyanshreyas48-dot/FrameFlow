package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.repository.TimelineRepository
import com.example.media.ExportCoordinator
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EditorViewModel
import com.example.ui.projects.ProjectsScreen
import com.example.ui.projects.ProjectsViewModel

object FrameFlowRoutes {
    const val PROJECTS = "projects"
    const val EDITOR = "editor/{projectId}"
    fun editorRoute(projectId: Long): String = "editor/$projectId"
}

@Composable
fun FrameFlowNavHost(
    repository: TimelineRepository,
    exportCoordinator: ExportCoordinator? = null,
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = FrameFlowRoutes.PROJECTS,
    ) {
        composable(FrameFlowRoutes.PROJECTS) {
            val projectsViewModel: ProjectsViewModel = viewModel(
                factory = ProjectsViewModel.Factory(repository),
            )
            ProjectsScreen(
                viewModel = projectsViewModel,
                onOpenProject = { projectId ->
                    navController.navigate(FrameFlowRoutes.editorRoute(projectId))
                },
            )
        }

        composable(
            route = FrameFlowRoutes.EDITOR,
            arguments = listOf(
                navArgument("projectId") { type = NavType.LongType },
            ),
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getLong("projectId") ?: -1L
            val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
            val editorViewModel: EditorViewModel = viewModel(
                factory = EditorViewModel.Factory(
                    projectId = projectId,
                    repository = repository,
                    appContext = appContext,
                    exportCoordinator = exportCoordinator,
                ),
            )
            EditorScreen(
                viewModel = editorViewModel,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
