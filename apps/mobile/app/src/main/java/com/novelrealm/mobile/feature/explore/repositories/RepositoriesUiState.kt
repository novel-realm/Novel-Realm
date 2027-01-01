// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 762f71d, app/src/main/java/eu/kanade/presentation/more/settings/screen/browse/
// ExtensionStoresViewModel.kt (ExtensionStoreScreenState and ExtensionStoreDialog).
// Modified for Novel Realm: one data class whose loading is a flag, as every state of the app is; one dialog for the
// link typed and for the one that opened the app.
package com.novelrealm.mobile.feature.explore.repositories

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.feature.explore.repositoryedit.RefusedLink

@Immutable
data class RepositoriesUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val repositories: List<ExtensionRepository> = emptyList(),
    val dialog: RepositoryDialog? = null,
    /** A refresh one of the repositories did not answer, their last lists kept. */
    val notices: List<NrNotice> = emptyList(),
) {
    val isEmpty: Boolean get() = repositories.isEmpty()
}

sealed interface RepositoryDialog {
    /** [offered] is the link that opened the app, which the dialog asks about; without one, the member types it. */
    data class Add(val offered: String? = null, val adding: Boolean = false, val refused: RefusedLink? = null) :
        RepositoryDialog

    data class Remove(val repository: ExtensionRepository) : RepositoryDialog
}
