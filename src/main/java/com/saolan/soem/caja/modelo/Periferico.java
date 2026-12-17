package com.saolan.soem.caja.modelo;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Catalogo PERIFERICO: dispositivo que el agente local controla desde la caja
 * (impresora, cajon, display o balanza). Agregado propio del modulo caja
 * ({@code /api/v1/perifericos}), sin columnas de auditoria y con borrado
 * logico por {@code estado}. Lo referencia {@code CAJA_PERI}, por eso expone
 * su propio combo.
 * <p>
 * Los datos del puerto serie ({@code puerto} a {@code flujo}, mas
 * {@code ascii}) y de la balanza ({@code digitoPeso}, {@code digitoCodi},
 * {@code factorDivi}) solo se llenan en los tipos que los usan; el resto
 * queda en {@code null} (ver {@code PerifericoServicio}).
 */
@Entity
@Table(name = "periferico")
public class Periferico implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "periferico_id")
    private Integer perifericoId;

    @Column(name = "descri", nullable = false, length = 100)
    private String descri;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoPeriferico tipo;

    @Column(name = "destino", length = 255)
    private String destino;

    @Column(name = "puerto", length = 6)
    private String puerto;

    @Column(name = "ascii", length = 32)
    private String ascii;

    @Column(name = "veloci")
    private Integer veloci;

    @Column(name = "datos")
    private Short datos;

    @Enumerated(EnumType.STRING)
    @Column(name = "parida", length = 10)
    private Paridad parida;

    @Column(name = "parada")
    private Short parada;

    @Enumerated(EnumType.STRING)
    @Column(name = "flujo", length = 10)
    private ControlFlujo flujo;

    @Column(name = "digito_peso")
    private Short digitoPeso;

    @Column(name = "digito_codi")
    private Short digitoCodi;

    @Column(name = "factor_divi")
    private Integer factorDivi;

    @Column(name = "estado", nullable = false)
    private Boolean estado;

    public Integer getPerifericoId() {
        return perifericoId;
    }

    public void setPerifericoId(Integer perifericoId) {
        this.perifericoId = perifericoId;
    }

    public String getDescri() {
        return descri;
    }

    public void setDescri(String descri) {
        this.descri = descri;
    }

    public TipoPeriferico getTipo() {
        return tipo;
    }

    public void setTipo(TipoPeriferico tipo) {
        this.tipo = tipo;
    }

    public String getDestino() {
        return destino;
    }

    public void setDestino(String destino) {
        this.destino = destino;
    }

    public String getPuerto() {
        return puerto;
    }

    public void setPuerto(String puerto) {
        this.puerto = puerto;
    }

    public String getAscii() {
        return ascii;
    }

    public void setAscii(String ascii) {
        this.ascii = ascii;
    }

    public Integer getVeloci() {
        return veloci;
    }

    public void setVeloci(Integer veloci) {
        this.veloci = veloci;
    }

    public Short getDatos() {
        return datos;
    }

    public void setDatos(Short datos) {
        this.datos = datos;
    }

    public Paridad getParida() {
        return parida;
    }

    public void setParida(Paridad parida) {
        this.parida = parida;
    }

    public Short getParada() {
        return parada;
    }

    public void setParada(Short parada) {
        this.parada = parada;
    }

    public ControlFlujo getFlujo() {
        return flujo;
    }

    public void setFlujo(ControlFlujo flujo) {
        this.flujo = flujo;
    }

    public Short getDigitoPeso() {
        return digitoPeso;
    }

    public void setDigitoPeso(Short digitoPeso) {
        this.digitoPeso = digitoPeso;
    }

    public Short getDigitoCodi() {
        return digitoCodi;
    }

    public void setDigitoCodi(Short digitoCodi) {
        this.digitoCodi = digitoCodi;
    }

    public Integer getFactorDivi() {
        return factorDivi;
    }

    public void setFactorDivi(Integer factorDivi) {
        this.factorDivi = factorDivi;
    }

    public Boolean getEstado() {
        return estado;
    }

    public void setEstado(Boolean estado) {
        this.estado = estado;
    }

    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof Periferico otroPeriferico)) {
            return false;
        }
        return perifericoId != null && perifericoId.equals(otroPeriferico.perifericoId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
