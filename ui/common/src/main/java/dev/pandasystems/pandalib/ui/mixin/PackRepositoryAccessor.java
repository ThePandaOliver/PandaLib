package dev.pandasystems.pandalib.ui.mixin;

import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/** Lets hot reload add the project's resource directories as resource packs. */
@Mixin(PackRepository.class)
public interface PackRepositoryAccessor {
	@Accessor("sources")
	Set<RepositorySource> pandalib$getSources();

	@Mutable
	@Accessor("sources")
	void pandalib$setSources(Set<RepositorySource> sources);
}
