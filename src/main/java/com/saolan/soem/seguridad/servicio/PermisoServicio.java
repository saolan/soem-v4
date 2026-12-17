package com.saolan.soem.seguridad.servicio;

import java.util.List;

import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;
import com.saolan.soem.compartido.seguridad.Accion;
import com.saolan.soem.seguridad.dto.PermisoDTO;
import com.saolan.soem.seguridad.dto.PermisoFiltroDTO;
import com.saolan.soem.seguridad.mapeador.PermisoMapeador;
import com.saolan.soem.seguridad.modelo.Permiso;
import com.saolan.soem.seguridad.repositorio.PermisoRepositorio;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link Permiso}:
 * <ul>
 * <li>{@code recurso}+{@code accion} es unico (restriccion tambien aplicada
 * en BD por la migracion V2).</li>
 * <li>{@code recurso} y {@code accion} se fijan al crear y no pueden cambiar:
 * los permisos asignados en {@code rol_perm} y los
 * {@code @RequierePermiso} del codigo dependen de ese par, asi que cambiarlo
 * redirigiria en silencio las asignaciones. Solo {@code descri} y
 * {@code valor} son modificables.</li>
 * </ul>
 * Sin {@code eliminar}: la tabla no tiene columna {@code estado} (ver Javadoc
 * de {@link Permiso}), y un borrado fisico romperia cualquier
 * {@code rol_perm} que ya lo referencie; para quitar un permiso a un rol se
 * usa {@code rol_perm.acceso}.
 */
@ApplicationScoped
public class PermisoServicio {

    @Inject
    private PermisoRepositorio permisoRepositorio;

    @Inject
    private PermisoMapeador permisoMapeador;

    public List<PermisoDTO> buscar(PermisoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return permisoRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(permisoMapeador::aPermisoDTO)
                .toList();
    }

    public long contar(PermisoFiltroDTO filtro) {
        return permisoRepositorio.contar(filtro);
    }

    public PermisoDTO buscarPorId(Integer permisoId) {
        return permisoMapeador.aPermisoDTO(obtenerOFallar(permisoId));
    }

    public List<ComboDTO> combo() {
        return permisoRepositorio.buscarCombo();
    }

    @Transactional
    public PermisoDTO crear(PermisoDTO permisoDTO) {
        PermisoDTO normalizado = normalizar(permisoDTO);
        validarUnicidad(normalizado.recurso(), normalizado.accion());

        Permiso permiso = permisoMapeador.aPermiso(normalizado);
        permisoRepositorio.crear(permiso);
        return permisoMapeador.aPermisoDTO(permiso);
    }

    @Transactional
    public PermisoDTO modificar(Integer permisoId, PermisoDTO permisoDTO) {
        Permiso permiso = obtenerOFallar(permisoId);
        PermisoDTO normalizado = normalizar(permisoDTO);
        validarInmutables(permiso, normalizado);

        permisoMapeador.actualizarEntidadDesdeDto(normalizado, permiso);
        return permisoMapeador.aPermisoDTO(permiso);
    }

    private Permiso obtenerOFallar(Integer permisoId) {
        return permisoRepositorio.buscarPorId(permisoId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró el permiso solicitado"));
    }

    private void validarUnicidad(String recurso, Accion accion) {
        permisoRepositorio.buscarPorRecursoYAccion(recurso, accion)
                .ifPresent(existente -> {
                    throw new ExcepcionConflicto("Ya existe un permiso para este recurso y acción",
                            List.of(new ErrorCampo("recurso", "Ya existe un permiso para este recurso y acción")));
                });
    }

    /**
     * El PUT es un reemplazo completo: el frontend reenvia {@code recurso} y
     * {@code accion}, que deben coincidir con los guardados.
     */
    private void validarInmutables(Permiso permiso, PermisoDTO permisoDTO) {
        if (!permiso.getRecurso().equals(permisoDTO.recurso())) {
            throw excepcionDeCampo("recurso", "El recurso del permiso no puede cambiar; cree un permiso nuevo");
        }
        if (permiso.getAccion() != permisoDTO.accion()) {
            throw excepcionDeCampo("accion", "La acción del permiso no puede cambiar; cree un permiso nuevo");
        }
    }

    private ExcepcionValidacion excepcionDeCampo(String campo, String mensaje) {
        return new ExcepcionValidacion(mensaje, List.of(new ErrorCampo(campo, mensaje)));
    }

    /** Descripcion sin espacios en los extremos; el recurso ya llega sin ellos por su formato. */
    private PermisoDTO normalizar(PermisoDTO dto) {
        return new PermisoDTO(dto.permisoId(), dto.descri().strip(), dto.recurso(), dto.accion(), dto.valor());
    }
}
