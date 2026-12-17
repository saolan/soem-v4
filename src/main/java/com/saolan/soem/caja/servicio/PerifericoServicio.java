package com.saolan.soem.caja.servicio;

import java.util.ArrayList;
import java.util.List;

import com.saolan.soem.caja.dto.PerifericoDTO;
import com.saolan.soem.caja.dto.PerifericoFiltroDTO;
import com.saolan.soem.caja.mapeador.PerifericoMapeador;
import com.saolan.soem.caja.modelo.Periferico;
import com.saolan.soem.caja.repositorio.PerifericoRepositorio;
import com.saolan.soem.compartido.dto.ComboDTO;
import com.saolan.soem.compartido.dto.ErrorCampo;
import com.saolan.soem.compartido.dto.ParametrosBusqueda;
import com.saolan.soem.compartido.excepcion.ExcepcionConflicto;
import com.saolan.soem.compartido.excepcion.ExcepcionNoEncontrado;
import com.saolan.soem.compartido.excepcion.ExcepcionValidacion;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Reglas de negocio del catalogo {@link Periferico}:
 * <ul>
 * <li>{@code descri} unica sin distinguir mayusculas; los textos (salvo
 * {@code ascii}) se guardan sin espacios en los extremos y en blanco cuentan
 * como {@code null}.</li>
 * <li>Campos segun el {@code tipo} (los que no aplican se guardan en
 * {@code null}, sin error):
 * <ul>
 * <li>IMPRESORA: {@code destino} obligatorio.</li>
 * <li>CAJA: {@code destino} obligatorio (la impresora a la que esta
 * conectado); {@code ascii} opcional (comando de apertura).</li>
 * <li>DISPLAY_SERIE: los seis datos del puerto serie obligatorios;
 * {@code ascii} opcional.</li>
 * <li>DISPLAY_MONITOR: ningun dato adicional.</li>
 * <li>BALANZA: {@code digitoPeso}, {@code digitoCodi} y {@code factorDivi}
 * obligatorios; los datos del puerto serie (para leer el peso en vivo) van
 * todos o ninguno.</li>
 * </ul>
 * </li>
 * <li>Alta: nace activo. {@code estado} solo cambia con
 * {@link #eliminar(Integer)} (borrado logico) y {@link #activar(Integer)}.</li>
 * </ul>
 */
@ApplicationScoped
public class PerifericoServicio {

    private static final String MENSAJE_OBLIGATORIO = "Es obligatorio para este tipo de periférico";

    @Inject
    private PerifericoRepositorio perifericoRepositorio;

    @Inject
    private PerifericoMapeador perifericoMapeador;

    public List<PerifericoDTO> buscar(PerifericoFiltroDTO filtro, ParametrosBusqueda parametrosBusqueda) {
        return perifericoRepositorio.buscarPaginado(filtro, parametrosBusqueda).stream()
                .map(perifericoMapeador::aPerifericoDTO)
                .toList();
    }

    public long contar(PerifericoFiltroDTO filtro) {
        return perifericoRepositorio.contar(filtro);
    }

    public PerifericoDTO buscarPorId(Integer perifericoId) {
        return perifericoMapeador.aPerifericoDTO(obtenerOFallar(perifericoId));
    }

    public List<ComboDTO> combo() {
        return perifericoRepositorio.buscarCombo();
    }

    @Transactional
    public PerifericoDTO crear(PerifericoDTO perifericoDTO) {
        PerifericoDTO depurado = aplicarReglasDeTipo(normalizar(perifericoDTO));
        validarUnicidad(depurado.descri(), null);

        Periferico periferico = perifericoMapeador.aPeriferico(depurado);
        periferico.setEstado(Boolean.TRUE);
        perifericoRepositorio.crear(periferico);
        return perifericoMapeador.aPerifericoDTO(periferico);
    }

    /** {@code estado} se ignora (ver {@link PerifericoMapeador}). */
    @Transactional
    public PerifericoDTO modificar(Integer perifericoId, PerifericoDTO perifericoDTO) {
        Periferico periferico = obtenerOFallar(perifericoId);
        PerifericoDTO depurado = aplicarReglasDeTipo(normalizar(perifericoDTO));
        validarUnicidad(depurado.descri(), perifericoId);

        perifericoMapeador.actualizarEntidadDesdeDto(depurado, periferico);
        return perifericoMapeador.aPerifericoDTO(periferico);
    }

    /** Borrado logico; idempotente si ya estaba inactivo. */
    @Transactional
    public void eliminar(Integer perifericoId) {
        obtenerOFallar(perifericoId).setEstado(Boolean.FALSE);
    }

    /** Revierte el borrado logico; idempotente si ya estaba activo. */
    @Transactional
    public PerifericoDTO activar(Integer perifericoId) {
        Periferico periferico = obtenerOFallar(perifericoId);
        periferico.setEstado(Boolean.TRUE);
        return perifericoMapeador.aPerifericoDTO(periferico);
    }

    private Periferico obtenerOFallar(Integer perifericoId) {
        return perifericoRepositorio.buscarPorId(perifericoId)
                .orElseThrow(() -> new ExcepcionNoEncontrado("No se encontró el periférico solicitado"));
    }

    private void validarUnicidad(String descri, Integer idExcluido) {
        if (perifericoRepositorio.buscarPorDescri(descri, idExcluido).isPresent()) {
            throw new ExcepcionConflicto("El periférico entra en conflicto con datos existentes",
                    List.of(new ErrorCampo("descri", "Ya existe un periférico con esta descripción")));
        }
    }

    /**
     * Valida los obligatorios del tipo (reporta todos los que falten) y
     * devuelve el DTO con los campos que no aplican en {@code null}.
     */
    PerifericoDTO aplicarReglasDeTipo(PerifericoDTO dto) {
        List<ErrorCampo> errores = new ArrayList<>();
        PerifericoDTO depurado = switch (dto.tipo()) {
            case IMPRESORA -> {
                exigir(errores, "destino", dto.destino());
                yield conCampos(dto, dto.destino(), null, false, false);
            }
            case CAJA -> {
                exigir(errores, "destino", dto.destino());
                yield conCampos(dto, dto.destino(), dto.ascii(), false, false);
            }
            case DISPLAY_SERIE -> {
                exigirPuertoSerie(errores, dto);
                yield conCampos(dto, null, dto.ascii(), true, false);
            }
            case DISPLAY_MONITOR -> conCampos(dto, null, null, false, false);
            case BALANZA -> {
                exigir(errores, "digitoPeso", dto.digitoPeso());
                exigir(errores, "digitoCodi", dto.digitoCodi());
                exigir(errores, "factorDivi", dto.factorDivi());
                if (tieneAlgunDatoSerie(dto)) {
                    exigirPuertoSerie(errores, dto);
                }
                yield conCampos(dto, null, null, true, true);
            }
        };
        if (!errores.isEmpty()) {
            throw new ExcepcionValidacion("Faltan datos obligatorios para el tipo de periférico " + dto.tipo(),
                    errores);
        }
        return depurado;
    }

    private void exigirPuertoSerie(List<ErrorCampo> errores, PerifericoDTO dto) {
        exigir(errores, "puerto", dto.puerto());
        exigir(errores, "veloci", dto.veloci());
        exigir(errores, "datos", dto.datos());
        exigir(errores, "parida", dto.parida());
        exigir(errores, "parada", dto.parada());
        exigir(errores, "flujo", dto.flujo());
    }

    private boolean tieneAlgunDatoSerie(PerifericoDTO dto) {
        return dto.puerto() != null || dto.veloci() != null || dto.datos() != null
                || dto.parida() != null || dto.parada() != null || dto.flujo() != null;
    }

    private void exigir(List<ErrorCampo> errores, String campo, Object valor) {
        if (valor == null) {
            errores.add(new ErrorCampo(campo, MENSAJE_OBLIGATORIO));
        }
    }

    /** Copia del DTO conservando solo los grupos de campos indicados. */
    private PerifericoDTO conCampos(PerifericoDTO dto, String destino, String ascii, boolean puertoSerie,
            boolean balanza) {
        return new PerifericoDTO(dto.perifericoId(), dto.descri(), dto.tipo(), destino,
                puertoSerie ? dto.puerto() : null,
                ascii,
                puertoSerie ? dto.veloci() : null,
                puertoSerie ? dto.datos() : null,
                puertoSerie ? dto.parida() : null,
                puertoSerie ? dto.parada() : null,
                puertoSerie ? dto.flujo() : null,
                balanza ? dto.digitoPeso() : null,
                balanza ? dto.digitoCodi() : null,
                balanza ? dto.factorDivi() : null,
                dto.estado());
    }

    /** Textos sin espacios en los extremos; los opcionales en blanco quedan en {@code null}. */
    private PerifericoDTO normalizar(PerifericoDTO dto) {
        return new PerifericoDTO(dto.perifericoId(), dto.descri().strip(), dto.tipo(), textoONulo(dto.destino()),
                textoONulo(dto.puerto()), asciiONulo(dto.ascii()), dto.veloci(), dto.datos(), dto.parida(),
                dto.parada(), dto.flujo(), dto.digitoPeso(), dto.digitoCodi(), dto.factorDivi(), dto.estado());
    }

    private String textoONulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    /** El comando ASCII se guarda tal cual: un espacio puede ser parte del comando. */
    private String asciiONulo(String ascii) {
        return ascii == null || ascii.isEmpty() ? null : ascii;
    }
}
